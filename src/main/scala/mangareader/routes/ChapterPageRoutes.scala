package mangareader.routes

import cats.effect.IO
import cats.syntax.all.*
import io.circe.syntax.*
import mangareader.repository.{ChapterPageRepository, ChapterRepository}
import mangareader.storage.FileStorage
import org.http4s.{AuthedRoutes, EntityDecoder, Header, HttpRoutes, Response, Status}
import org.http4s.circe.*
import org.http4s.dsl.io.*
import org.typelevel.ci.CIString
import org.typelevel.doobie.hikari.HikariTransactor
import org.typelevel.doobie.implicits.*
import fs2.{Chunk, Stream}

import java.util.UUID
import cats.effect.Ref
import fs2.Pull
import mangareader.models.UserRole.Moderator
import mangareader.security.{Authorization, TokenClaims}

object ChapterPageRoutes {
  private def unauthorized: IO[Response[IO]] =
    IO.pure(
      Response[IO](status = Status.Unauthorized)
        .putHeaders(
          Header.Raw(
            CIString("WWW-Authenticate"),
            """Bearer realm="manga-reader""""
          )
        )
        .withEntity("Missing or invalid bearer token")
    )

  private class UnsupportedImageFormatException
      extends RuntimeException("Unsupported image format")

  private def inspectImage(
      bytes: Stream[IO, Byte],
      formatRef: Ref[IO, Option[ImageFormat]]
  ): Stream[IO, Byte] = {
    bytes.pull
      .unconsN(12, allowFewer = true)
      .flatMap {
        case Some((header, tail)) =>
          detectImageFormat(header) match {

            case Some(format) =>
              Pull.eval(formatRef.set(Some(format))) >>
                Pull.output(header) >>
                tail.pull.echo

            case None =>
              Pull.raiseError[IO](new UnsupportedImageFormatException)
          }

        case None =>
          Pull.raiseError[IO](new UnsupportedImageFormatException)
      }
      .stream
  }

  private case class ImageFormat(contentType: String)

  private def matches(
      header: Chunk[Byte],
      offset: Int,
      signature: Seq[Int]
  ): Boolean =
    header.size >= offset + signature.size &&
      signature.indices.forall { i =>
        (header(offset + i) & 0xff) == signature(i)
      }

  private def detectImageFormat(
      header: Chunk[Byte]
  ): Option[ImageFormat] = {

    if (matches(header, 0, Seq(0xff, 0xd8, 0xff)))
      Some(ImageFormat("image/jpeg"))
    else if (
      matches(
        header,
        0,
        Seq(0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
      )
    )
      Some(ImageFormat("image/png"))
    else if (
      matches(header, 0, Seq(0x52, 0x49, 0x46, 0x46)) &&
      matches(header, 8, Seq(0x57, 0x45, 0x42, 0x50))
    )
      Some(ImageFormat("image/webp"))
    else
      None
  }

  private val MaxImageSize = 20L * 1024 * 1024

  private class FileTooLargeException
      extends RuntimeException("Image exceeds maximum allowed size")

  private def limitBytes(
      bytes: Stream[IO, Byte],
      maxBytes: Long
  ): Stream[IO, Byte] = {

    bytes.chunks
      .evalMapAccumulate(0L) { (total, chunk) =>
        val newTotal = total + chunk.size.toLong

        if (newTotal > maxBytes)
          IO.raiseError[(Long, Chunk[Byte])](
            new FileTooLargeException
          )
        else
          IO.pure((newTotal, chunk))
      }
      .flatMap { case (_, chunk) =>
        Stream.chunk(chunk)
      }
  }

  def routes(
      xa: HikariTransactor[IO],
      storage: FileStorage,
      jwtAuthenticator: JwtAuthenticator
  ): HttpRoutes[IO] = {
    val unauthorizedRoutes: HttpRoutes[IO] =
      HttpRoutes.of[IO] {
        case POST -> Root / "api" / "manga" / LongVar(_) /
            "chapters" / LongVar(_) / "pages" / IntVar(_) =>
          unauthorized

        case PUT -> Root / "api" / "manga" / LongVar(_) /
            "chapters" / LongVar(_) / "pages" / IntVar(_) =>
          unauthorized

        case DELETE -> Root / "api" / "manga" / LongVar(_) /
            "chapters" / LongVar(_) / "pages" / IntVar(_) =>
          unauthorized
      }
    val publicRoutes: HttpRoutes[IO] =
      HttpRoutes.of[IO] {
        case GET -> Root / "api" / "manga" / LongVar(mangaId) /
            "chapters" / LongVar(chapterId) / "pages" / IntVar(pageNumber) =>
          ChapterPageRepository
            .findByChapterAndNumber(mangaId, chapterId, pageNumber)
            .transact(xa)
            .flatMap {
              case None =>
                NotFound("Page not found")

              case Some(page) =>
                val response = Response[IO](status = Status.Ok)
                  .withBodyStream(storage.read(page.storageKey))
                  .putHeaders(
                    Header.Raw(
                      CIString("Content-Type"),
                      page.contentType
                    )
                  )

                IO.pure(response)
            }

        case GET -> Root / "api" / "manga" /
            LongVar(mangaId) / "chapters" / LongVar(chapterId) / "pages" =>
          ChapterPageRepository
            .findPageNumbers(mangaId, chapterId)
            .transact(xa)
            .flatMap(pages => Ok(pages.asJson))
      }

    val protectedRoutes: AuthedRoutes[TokenClaims, IO] =
      AuthedRoutes.of[TokenClaims, IO] {
        case DELETE -> Root / "api" / "manga" / LongVar(mangaId) / "chapters" /
            LongVar(chapterId) / "pages" / IntVar(pageNumber) as claims =>
          Authorization.moderatorOnly(claims) {
            ChapterPageRepository
              .delete(chapterId, mangaId, pageNumber)
              .transact(xa)
              .flatMap {
                case None => NotFound("Page not found")
                case Some(storageKey) =>
                  storage
                    .delete(storageKey)
                    .flatMap(_ => NoContent())
              }
          }
        case request @ POST -> Root / "api" / "manga" /
            LongVar(mangaId) / "chapters" /
            LongVar(chapterId) / "pages" / IntVar(pageNumber) as claims =>
          Authorization.moderatorOnly(claims) {
            if (pageNumber <= 0)
              BadRequest("Page number must be positive")
            else {
              EntityDecoder
                .mixedMultipartResource[IO]()
                .use { decoder =>
                  request.req
                    .decodeWith(decoder, strict = true) { multipart =>
                      multipart.parts
                        .find(
                          _.name
                            .contains("file")
                        ) match {
                        case None =>
                          BadRequest("File is missing")

                        case Some(filePart) =>
                          val storageKey =
                            s"$mangaId/$chapterId/${UUID.randomUUID()}"

                          Ref
                            .of[IO, Option[ImageFormat]](None)
                            .flatMap { formatRef =>
                              ChapterRepository
                                .findByIdAndMangaId(chapterId, mangaId)
                                .transact(xa)
                                .flatMap {
                                  case None =>
                                    NotFound("Chapter not found")

                                  case Some(_) =>
                                    for {
                                      _ <- storage.write(
                                        storageKey,
                                        limitBytes(
                                          inspectImage(filePart
                                            .body, formatRef),
                                          MaxImageSize
                                        )
                                      )

                                      _ <- (
                                        for {
                                          format <- formatRef.get
                                            .flatMap {
                                              case Some(value) => IO.pure(value)
                                              case None =>
                                                IO.raiseError[ImageFormat](
                                                  new IllegalStateException(
                                                    "Image format was not detected"
                                                  )
                                                )
                                            }
                                          size <- storage.size(storageKey)

                                          _ <- ChapterPageRepository
                                            .insert(
                                              chapterId,
                                              pageNumber,
                                              storageKey,
                                              format
                                                .contentType,
                                              size
                                            )
                                            .transact(xa)

                                        } yield ()
                                        ).handleErrorWith { originalError =>
                                        storage
                                          .delete(storageKey)
                                          .attempt
                                          .flatMap {
                                            case Right(_) =>
                                              IO.raiseError[Unit](originalError)

                                            case Left(deleteError) =>
                                              IO.delay(
                                                  originalError
                                                    .addSuppressed(deleteError)
                                                )
                                                .flatMap(_ =>
                                                  IO.raiseError[Unit](originalError)
                                                )
                                          }
                                      }

                                      response <- Created()
                                    } yield response
                                }
                            }
                      }
                    }
                    .handleErrorWith {
                      case _: FileTooLargeException =>
                        IO.pure(
                          Response[IO](status = Status
                            .PayloadTooLarge)
                            .withEntity("Image exceeds 20 MiB")
                        )
                      case _: UnsupportedImageFormatException =>
                        IO.pure(
                          Response[IO](status = Status
                            .UnsupportedMediaType)
                            .withEntity("Unsupported image format")
                        )

                      case error =>
                        IO.raiseError(error)
                    }
                }
            }
          }
        case request @ PUT -> Root / "api" / "manga" / LongVar(mangaId)
            / "chapters" / LongVar(chapterId) / "pages" / IntVar(
              pageNumber
            ) as claims =>
          Authorization.moderatorOnly(claims) {
            if (pageNumber <= 0)
              BadRequest("Page number must be positive")
            else {
              EntityDecoder
                .mixedMultipartResource[IO]()
                .use { decoder =>
                  request.req
                    .decodeWith(decoder, strict = true) { multipart =>
                      multipart.parts
                        .find(
                          _.name
                            .contains("file")
                        ) match {
                        case None => BadRequest("File is missing")
                        case Some(filePart) =>
                          Ref
                            .of[IO, Option[ImageFormat]](None)
                            .flatMap { formatRef =>
                              ChapterPageRepository
                                .findByChapterAndNumber(
                                  mangaId,
                                  chapterId,
                                  pageNumber
                                )
                                .transact(xa)
                                .flatMap {
                                  case None => NotFound("Page not found")
                                  case Some(oldPage) =>
                                    val newStorageKey =
                                      s"$mangaId/$chapterId/${UUID.randomUUID()}"

                                    for {
                                      _ <- storage.write(
                                        newStorageKey,
                                        limitBytes(
                                          inspectImage(filePart
                                            .body, formatRef),
                                          MaxImageSize
                                        )
                                      )

                                      updateResult <- (
                                        for {
                                          format <- formatRef.get
                                            .flatMap {
                                              case Some(value) => IO.pure(value)
                                              case None =>
                                                IO.raiseError[ImageFormat](
                                                  new IllegalStateException(
                                                    "Image format was not detected"
                                                  )
                                                )
                                            }
                                          size <- storage.size(newStorageKey)
                                          updated <- ChapterPageRepository
                                            .update(
                                              chapterId,
                                              pageNumber,
                                              newStorageKey,
                                              format
                                                .contentType,
                                              size
                                            )
                                            .transact(xa)
                                        } yield updated
                                        ).handleErrorWith { originalError =>
                                        storage
                                          .delete(newStorageKey)
                                          .attempt
                                          .flatMap {
                                            case Right(_) =>
                                              IO.raiseError[Int](originalError)

                                            case Left(deleteError) =>
                                              IO.delay(
                                                  originalError
                                                    .addSuppressed(deleteError)
                                                )
                                                .flatMap(_ =>
                                                  IO.raiseError[Int](originalError)
                                                )
                                          }
                                      }

                                      response <- updateResult match {
                                        case 1 =>
                                          storage
                                            .delete(oldPage
                                              .storageKey)
                                            .handleErrorWith { error =>
                                              IO.println(
                                                s"Failed to delete old file: ${
                                                  error
                                                    .getMessage
                                                }"
                                              )
                                            }
                                            .flatMap(_ => Ok("Page updated"))
                                        case 0 =>
                                          for {
                                            _ <- storage.delete(newStorageKey)
                                            response <- NotFound("Page not found")
                                          } yield response
                                        case other =>
                                          for {
                                            _ <- storage.delete(newStorageKey)
                                            err <- IO.raiseError[Response[IO]](
                                              new IllegalStateException(
                                                s"Unexpected UPDATE result: $other"
                                              )
                                            )
                                          } yield err
                                      }
                                    } yield response
                                }
                            }
                      }

                    }
                }
                .handleErrorWith {
                  case _: FileTooLargeException =>
                    IO.pure(
                      Response[IO](status = Status
                        .PayloadTooLarge)
                        .withEntity("Image exceeds 20 MiB")
                    )

                  case _: UnsupportedImageFormatException =>
                    IO.pure(
                      Response[IO](status = Status
                        .UnsupportedMediaType)
                        .withEntity("Unsupported image format")
                    )

                  case error =>
                    IO.raiseError(error)
                }
            }
          }
      }

    val authenticatedRoutes: HttpRoutes[IO] =
      jwtAuthenticator.middleware(protectedRoutes)

    publicRoutes <+> authenticatedRoutes <+> unauthorizedRoutes
  }
}
