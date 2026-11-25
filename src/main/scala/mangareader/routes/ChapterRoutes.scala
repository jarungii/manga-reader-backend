package mangareader.routes

import cats.effect.IO
import io.circe.syntax.*
import mangareader.database.DatabaseErrors
import mangareader.repository.ChapterRepository
import mangareader.requests.CreateChapterRequest
import org.http4s.HttpRoutes
import org.http4s.circe.*
import org.http4s.circe.CirceEntityCodec.circeEntityDecoder
import org.http4s.dsl.io.*
import org.typelevel.doobie.hikari.HikariTransactor
import org.typelevel.doobie.implicits.*

object ChapterRoutes {
  def routes(xa: HikariTransactor[IO]): HttpRoutes[IO] = HttpRoutes
    .of[IO] {
      case request@POST -> Root / "api" / "manga" / LongVar(mangaId) / "chapters" =>
        request.attemptAs[CreateChapterRequest]
          .value
          .flatMap {
            case Right(data) =>
              CreateChapterRequest.validate(data) match {
                case Right(value) =>
                  ChapterRepository.insert(mangaId, value
                      .chapterNumber, value
                      .title)
                    .transact(xa)
                    .attempt
                    .flatMap {
                      case Right(chapterId) => Created(chapterId
                        .asJson)

                      case Left(err) if DatabaseErrors.isDuplicateMangaChapterNum(err) =>
                        Conflict("Chapter with this number already exists")

                      case Left(err) if DatabaseErrors.isMissingManga(err) =>
                        NotFound("Manga not found")

                      case Left(err) => IO.raiseError(err)
                    }
                case Left(msg) => BadRequest(msg)
              }
            case Left(error) => BadRequest(error
              .message)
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
          .flatMap {
            case 0 => NotFound("Chapter not found")
            case _ => NoContent()
          }
      case GET -> Root / "api" / "manga" / LongVar(mangaId) / "chapters" / LongVar(chapterId) =>
        ChapterRepository
          .findByIdAndMangaId(chapterId, mangaId)
          .transact(xa)
          .flatMap {
            case Some(chapter) => Ok(chapter
              .asJson)
            case _ => NotFound("chapter not found")
          }
      case GET -> Root / "api" / "manga" / LongVar(id) / "chapters" =>
        ChapterRepository.findByMangaId(id)
          .transact(xa)
          .flatMap(chapters => Ok(chapters
            .asJson))

    }

}
