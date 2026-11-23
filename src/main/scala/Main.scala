import cats.effect.{IO, IOApp}
import com.comcast.ip4s.*
import org.http4s.circe.*
import io.circe.syntax.*
import org.http4s.HttpRoutes
import org.http4s.dsl.io.*
import org.http4s.implicits.*
import org.http4s.ember.server.EmberServerBuilder
import org.typelevel.doobie.hikari.HikariTransactor
import org.typelevel.doobie.implicits.*
import org.typelevel.doobie.*
import org.http4s.{Header, Response, Status}
import org.typelevel.ci.CIString
import org.http4s.EntityDecoder

import org.http4s.circe.CirceEntityCodec.circeEntityDecoder

object Main extends IOApp.Simple {

  def routes(xa: HikariTransactor[IO], storage: FileStorage): HttpRoutes[IO] = HttpRoutes.of[IO] {
    case request@POST -> Root / "api" / "manga" /
      LongVar(mangaId) / "chapters" / LongVar(chapterId) / "pages" =>

      EntityDecoder.mixedMultipartResource[IO]().use { decoder =>
        request.decodeWith(decoder, strict = true) { multipart =>
          multipart.parts.find(_.name.contains("file")) match {
            case None =>
              BadRequest("File is missing")

            case Some(filePart) =>
              val storageKey = s"$mangaId/$chapterId/upload-test.jpg"

              storage.write(storageKey, filePart.body)
                .flatMap(_ => Ok(s"File saved: $storageKey"))
          }
        }
      }


    case GET -> Root / "api" / "manga" /
      LongVar(mangaId) / "chapters" / LongVar(chapterId) / "pages" =>
      ChapterPageRepository
        .findPageNumbers(mangaId, chapterId)
        .transact(xa).flatMap(pages => Ok(pages.asJson))  
        .handleErrorWith {
          case _: java.nio.file.FileAlreadyExistsException =>
            Conflict("File already exists")

          case error =>
            IO.raiseError(error)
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
    
    case GET -> Root / "api" / "health" =>
      Ok("Manga reader is running")

    case GET -> Root / "api" / "manga" =>
      MangaRepository.findAll.transact(xa).flatMap(list => Ok(list.asJson))

    case GET -> Root / "api" / "manga" / LongVar(id) =>
      MangaRepository.findById(id).transact(xa).flatMap {
        case Some(value) => Ok(value.asJson)
        case None => NotFound("sorry we don't have that manga yet ^^'")
      }

    case GET -> Root / "api" / "manga" / LongVar(id) / "chapters" =>
      ChapterRepository.findByMangaId(id).transact(xa).flatMap(chapters => Ok(chapters.asJson))

    case GET -> Root / "api" / "manga" / LongVar(mangaId) / "chapters" / LongVar(chapterId) =>
      ChapterRepository
        .findByIdAndMangaId(chapterId, mangaId)
        .transact(xa)
        .flatMap {
          case Some(chapter) => Ok(chapter.asJson)
          case _ => NotFound("chapter not found")
        }

    case request@POST -> Root / "api" / "manga" =>
      request.attemptAs[CreateMangaRequest].value.flatMap {
        case Left(error) => BadRequest(error.message)
        case Right(mangaRequest) =>
          CreateMangaRequest.validate(mangaRequest) match {
            case Right(trimmedMangaRequest) =>
              MangaRepository.insert(trimmedMangaRequest.title, trimmedMangaRequest.description)
                .transact(xa)
                .attempt
                .flatMap {
                  case Right(id) => Created(id.asJson)
                  case Left(error) =>
                    if DatabaseErrors.isDuplicateMangaTitle(error) then Conflict("This manga title already exists")
                    else InternalServerError()
                }
            case Left(msg) => BadRequest(msg)
          }
      }

    case request@PUT -> Root / "api" / "manga" / LongVar(id) =>
      request.attemptAs[CreateMangaRequest].value.flatMap {
        case Right(data) =>
          CreateMangaRequest.validate(data) match {
            case Right(validData) =>
              MangaRepository.update(id, validData.title, validData.description)
                .transact(xa)
                .attempt
                .flatMap {
                  case Right(0) => NotFound("Manga not found")

                  case Right(_) => Ok("Manga updated")

                  case Left(error) if DatabaseErrors.isDuplicateMangaTitle(error) =>
                    Conflict("This manga title already exists")

                  case Left(error) =>
                    IO.raiseError(error)
                }
            case Left(msg) => BadRequest(msg)
          }
        case Left(error) => BadRequest(error.message)
      }

    case DELETE -> Root / "api" / "manga" / LongVar(id) =>
      MangaRepository
        .delete(id)
        .transact(xa)
        .flatMap {
          case 0 => NotFound("Manga not found")
          case _ => NoContent()
        }

    case request@POST -> Root / "api" / "manga" / LongVar(mangaId) / "chapters" =>
      request.attemptAs[CreateChapterRequest].value.flatMap {
        case Right(data) =>
          CreateChapterRequest.validate(data) match {
            case Right(value) =>
              ChapterRepository.insert(mangaId, value.chapterNumber, value.title)
                .transact(xa).attempt.flatMap {
                  case Right(chapterId) => Created(chapterId.asJson)

                  case Left(err) if DatabaseErrors.isDuplicateMangaChapterNum(err) =>
                    Conflict("Chapter with this number already exists")

                  case Left(err) if DatabaseErrors.isMissingManga(err) =>
                    NotFound("Manga not found")

                  case Left(err) => IO.raiseError(err)
                }
            case Left(msg) => BadRequest(msg)
          }
        case Left(error) => BadRequest(error.message)
      }

    case request@PUT -> Root / "api" / "manga" / LongVar(mangaId) / "chapters" / LongVar(chapterId) =>
      request.attemptAs[CreateChapterRequest].value.flatMap {
        case Left(error) => BadRequest(error.message)
        case Right(value) =>
          CreateChapterRequest.validate(value) match {
            case Left(msg) => BadRequest(msg)
            case Right(value) =>
              ChapterRepository
                .updateByIdAndMangaId(chapterId, mangaId, value.chapterNumber, value.title)
                .transact(xa)
                .attempt
                .flatMap {
                  case Right(0) => NotFound("Chapter not found")

                  case Right(_) => Ok("Chapter updated")

                  case Left(error) if DatabaseErrors.isDuplicateMangaChapterNum(error) =>
                    Conflict("Chapter with that number and mangaId already exists")

                  case Left(error) =>
                    IO.raiseError(error)
                }
          }
      }

    case DELETE -> Root / "api" / "manga" / LongVar(mangaId) / "chapters" / LongVar(chapterId) =>
      ChapterRepository
        .deleteByIdAndMangaId(chapterId, mangaId)
        .transact(xa)
        .flatMap{
          case 0 => NotFound("Chapter not found")
          case _ => NoContent()
        }
  }

  override def run: IO[Unit] = {
    val storage = new FileStorage(
      java.nio.file.Paths.get(sys.env("MANGA_STORAGE_PATH"))
    )

    Database.transactor.use { xa =>
      EmberServerBuilder
        .default[IO]
        .withHost(ipv4"127.0.0.1")
        .withPort(port"8080")
        .withHttpApp(routes(xa, storage).orNotFound)
        .build
        .use(_ => IO.never[Unit])
    }
  }



}
