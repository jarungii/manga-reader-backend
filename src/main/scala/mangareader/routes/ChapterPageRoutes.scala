package mangareader.routes

import cats.effect.IO
import io.circe.syntax.*
import mangareader.repository.{ChapterPageRepository, ChapterRepository}
import mangareader.storage.FileStorage
import org.http4s.{EntityDecoder, Header, HttpRoutes, Response, Status}
import org.http4s.circe.*
import org.http4s.dsl.io.*
import org.typelevel.ci.CIString
import org.typelevel.doobie.hikari.HikariTransactor
import org.typelevel.doobie.implicits.*


import java.util.UUID

object ChapterPageRoutes {
  def routes(xa: HikariTransactor[IO], storage: FileStorage): HttpRoutes[IO] = HttpRoutes
    .of[IO] {
      case DELETE -> Root / "api" / "manga" /
        LongVar(mangaId) / "chapters" /
        LongVar(chapterId) / "pages" / IntVar(pageNumber) =>
        ChapterPageRepository
          .delete(chapterId, mangaId, pageNumber)
          .transact(xa)
          .flatMap {
            case None => NotFound("Page not found")
            case Some(storageKey) =>
              storage.delete(storageKey)
                .flatMap(_ => NoContent())
          }
      case GET -> Root / "api" / "manga" / LongVar(mangaId) /
        "chapters" / LongVar(chapterId) / "pages" / IntVar(pageNumber) =>
        ChapterPageRepository
          .findByChapterAndNumber(mangaId, chapterId, pageNumber)
          .transact(xa)
          .flatMap {
            case None =>
              NotFound("Page not found")

            case Some(page) =>
              val response = Response[IO](status = Status
                .Ok)
                .withBodyStream(storage.read(page
                  .storageKey))
                .putHeaders(
                  Header.Raw(
                    CIString("Content-Type"),
                    page
                      .contentType
                  )
                )

              IO.pure(response)
          }

      case GET -> Root / "api" / "manga" /
        LongVar(mangaId) / "chapters" / LongVar(chapterId) / "pages" =>
        ChapterPageRepository
          .findPageNumbers(mangaId, chapterId)
          .transact(xa)
          .flatMap(pages => Ok(pages
            .asJson))

      case request@POST -> Root / "api" / "manga" /
        LongVar(mangaId) / "chapters" /
        LongVar(chapterId) / "pages" / IntVar(pageNumber) =>

        if (pageNumber <= 0)
          BadRequest("Page number must be positive")
        else {
          EntityDecoder.mixedMultipartResource[IO]()
            .use { decoder =>
              request.decodeWith(decoder, strict = true) { multipart =>
                multipart.parts
                  .find(_.name
                    .contains("file")) match {
                  case None =>
                    BadRequest("File is missing")

                  case Some(filePart) =>
                    val storageKey = s"$mangaId/$chapterId/${UUID.randomUUID()}.jpg"

                    ChapterRepository
                      .findByIdAndMangaId(chapterId, mangaId)
                      .transact(xa)
                      .flatMap {
                        case None =>
                          NotFound("Chapter not found")

                        case Some(_) =>
                          for {
                            _ <- storage.write(storageKey, filePart
                              .body)


                            _ <- (
                              for {
                                size <- storage.size(storageKey)

                                _ <- ChapterPageRepository
                                  .insert(
                                    chapterId,
                                    pageNumber,
                                    storageKey,
                                    "image/jpeg",
                                    size
                                  )
                                  .transact(xa)

                              } yield ()
                              ).handleErrorWith { originalError =>
                              storage.delete(storageKey)
                                .attempt
                                .flatMap {
                                  case Right(_) =>
                                    IO.raiseError[Unit](originalError)

                                  case Left(deleteError) =>
                                    IO.delay(originalError.addSuppressed(deleteError))
                                      .flatMap(_ => IO.raiseError[Unit](originalError))
                                }
                            }

                            response <- Created()
                          } yield response
                      }
                }
              }
            }
        }

      case request@PUT -> Root / "api" / "manga" / LongVar(mangaId)
        / "chapters" / LongVar(chapterId) / "pages" / IntVar(pageNumber) =>

        if (pageNumber <= 0)
          BadRequest("Page number must be positive")
        else {
          EntityDecoder.mixedMultipartResource[IO]()
            .use { decoder =>
              request.decodeWith(decoder, strict = true) { multipart =>
                multipart.parts.find(_.name.contains("file")) match {
                  case None => BadRequest("File is missing")
                  case Some(filePart) =>
                    ChapterPageRepository
                      .findByChapterAndNumber(mangaId, chapterId, pageNumber)
                      .transact(xa)
                      .flatMap {
                        case None => NotFound("Page not found")
                        case Some(oldPage) =>
                          val newStorageKey =
                            s"$mangaId/$chapterId/${UUID.randomUUID()}.jpg"

                          for {
                            _ <- storage.write(newStorageKey, filePart.body)

                            updateResult <- (
                              for {
                                size <- storage.size(newStorageKey)
                                updated <-  ChapterPageRepository
                                  .update(
                                    chapterId,
                                    pageNumber,
                                    newStorageKey,
                                    "image/jpeg",
                                    size).transact(xa)
                              } yield updated
                            ).handleErrorWith {
                              originalError =>
                                storage.delete(newStorageKey)
                                  .attempt
                                  .flatMap {
                                    case Right(_) =>
                                      IO.raiseError[Int](originalError)

                                    case Left(deleteError) =>
                                      IO.delay(
                                          originalError.addSuppressed(deleteError)
                                        )
                                        .flatMap(_ =>
                                          IO.raiseError[Int](originalError)
                                        )
                                  }
                            }

                            response <- updateResult match {
                              case 1 => storage.delete(oldPage.storageKey)
                                .handleErrorWith { error =>
                                  IO.println(
                                    s"Failed to delete old file: ${error.getMessage}"
                                  )
                                }
                                .flatMap(_ => Ok("Page updated"))
                              case 0 => for {
                                _ <- storage.delete(newStorageKey)
                                response <- NotFound("Page not found")
                              } yield response
                              case other =>  IO.raiseError[Response[IO]](
                                new IllegalStateException(
                                  s"Unexpected UPDATE result: $other"
                                )
                              )
                            }
                          } yield response
                      }
                }
              }
            }
        }

    }

}
