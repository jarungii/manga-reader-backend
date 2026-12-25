package mangareader.routes

import cats.effect.IO
import io.circe.Json
import mangareader.database.TestDatabase
import mangareader.models.UserRole.Moderator
import mangareader.repository.{ChapterRepository, MangaRepository}
import mangareader.security.JwtService
import munit.CatsEffectSuite
import org.http4s.headers.Authorization
import org.http4s.circe.CirceEntityCodec.{
  circeEntityDecoder,
  circeEntityEncoder
}
import org.http4s.implicits.*
import org.http4s.{AuthScheme, Credentials, Method, Request, Status}
import org.typelevel.doobie.hikari.HikariTransactor
import org.typelevel.doobie.syntax.all.*

class ChapterRoutesSuite extends CatsEffectSuite {

  private val jwtSecret =
    "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="

  private val jwtService = new JwtService(jwtSecret)
  private val jwtAuthenticator = new JwtAuthenticator(jwtService)

  private def authHeader(token: String) =
    Authorization(
      Credentials.Token(AuthScheme.Bearer, token)
    )

  private def chaptersUri(mangaId: Long) =
    uri"/api/manga" / mangaId.toString / "chapters"

  private def chapterUri(mangaId: Long, chapterId: Long) =
    chaptersUri(mangaId) / chapterId.toString

  private def seedManga(xa: HikariTransactor[IO]): IO[Long] =
    MangaRepository
      .insert("Test Manga", None)
      .transact(xa)

  private def seedChapter(
                           xa: HikariTransactor[IO]
                         ): IO[(Long, Long)] =
    for {
      mangaId <- seedManga(xa)
      chapterId <- ChapterRepository
        .insert(mangaId, 1, "Original chapter")
        .transact(xa)
    } yield (mangaId, chapterId)

  test("GET returns chapter list") {
    TestDatabase.withCleanDatabase { xa =>
      val app = ChapterRoutes
        .routes(xa, jwtAuthenticator)
        .orNotFound

      for {
        mangaId <- seedManga(xa)

        _ <- ChapterRepository
          .insert(mangaId, 1, "Chapter 1")
          .transact(xa)

        _ <- ChapterRepository
          .insert(mangaId, 2, "Chapter 2")
          .transact(xa)

        request = Request[IO](
          method = Method.GET,
          uri = chaptersUri(mangaId)
        )

        response <- app.run(request)
        responseJson <- response.as[Json]

      } yield {
        assertEquals(response.status, Status.Ok)
        assertEquals(responseJson.asArray.map(_.size), Some(2))
      }
    }
  }

  test("POST creates chapter and returns its id") {
    TestDatabase.withCleanDatabase { xa =>
      val app = ChapterRoutes
        .routes(xa, jwtAuthenticator)
        .orNotFound

      val body = Json.obj(
        "chapterNumber" -> Json.fromInt(3),
        "title" -> Json.fromString("New chapter")
      )

      for {
        mangaId <- seedManga(xa)
        token <- jwtService.createAccessToken(1L, Moderator)

        request = Request[IO](
          method = Method.POST,
          uri = chaptersUri(mangaId)
        )
          .withEntity(body)
          .putHeaders(authHeader(token))

        response <- app.run(request)
        chapterId <- response.as[Long]

        getRequest = Request[IO](
          method = Method.GET,
          uri = chapterUri(mangaId, chapterId)
        )

        getResponse <- app.run(getRequest)
        chapterJson <- getResponse.as[Json]

      } yield {
        assertEquals(response.status, Status.Created)
        assertEquals(getResponse.status, Status.Ok)

        assertEquals(
          chapterJson.hcursor.get[Int]("chapterNumber"),
          Right(3)
        )

        assertEquals(
          chapterJson.hcursor.get[String]("title"),
          Right("New chapter")
        )
      }
    }
  }

  test("POST with existing chapter number returns Conflict") {
    TestDatabase.withCleanDatabase { xa =>
      val app = ChapterRoutes
        .routes(xa, jwtAuthenticator)
        .orNotFound

      val body = Json.obj(
        "chapterNumber" -> Json.fromInt(1),
        "title" -> Json.fromString("Chapter 1")
      )

      for {
        mangaId <- seedManga(xa)
        token <- jwtService.createAccessToken(1L, Moderator)

        defRequest = Request[IO](
          method = Method.POST,
          uri = chaptersUri(mangaId)
        )
          .withEntity(body)
          .putHeaders(authHeader(token))

        firstResponse <- app.run(defRequest)
        secondResponse <- app.run(defRequest)

      } yield {
        assertEquals(firstResponse.status, Status.Created)
        assertEquals(secondResponse.status, Status.Conflict)
      }
    }
  }

  test("POST with nonexistent manga returns NotFound") {
    TestDatabase.withCleanDatabase { xa =>
      val app = ChapterRoutes
        .routes(xa, jwtAuthenticator)
        .orNotFound

      val body = Json.obj(
        "chapterNumber" -> Json.fromInt(1),
        "title" -> Json.fromString("Chapter 1")
      )

      for {
        token <- jwtService.createAccessToken(1L, Moderator)

        request = Request[IO](
          method = Method.POST,
          uri = chaptersUri(999999L)
        )
          .withEntity(body)
          .putHeaders(authHeader(token))

        response <- app.run(request)

      } yield {
        assertEquals(response.status, Status.NotFound)
      }
    }
  }

  test("PUT updates existing chapter") {
    TestDatabase.withCleanDatabase { xa =>
      val app = ChapterRoutes
        .routes(xa, jwtAuthenticator)
        .orNotFound

      val body = Json.obj(
        "chapterNumber" -> Json.fromInt(2),
        "title" -> Json.fromString("Updated chapter")
      )

      for {
        (mangaId, chapterId) <- seedChapter(xa)
        token <- jwtService.createAccessToken(1L, Moderator)

        putRequest = Request[IO](
          method = Method.PUT,
          uri = chapterUri(mangaId, chapterId)
        )
          .withEntity(body)
          .putHeaders(authHeader(token))

        putResponse <- app.run(putRequest)

        getRequest = Request[IO](
          method = Method.GET,
          uri = chapterUri(mangaId, chapterId)
        )

        getResponse <- app.run(getRequest)
        chapterJson <- getResponse.as[Json]

      } yield {
        assertEquals(putResponse.status, Status.Ok)
        assertEquals(getResponse.status, Status.Ok)

        assertEquals(
          chapterJson.hcursor.get[Int]("chapterNumber"),
          Right(2)
        )

        assertEquals(
          chapterJson.hcursor.get[String]("title"),
          Right("Updated chapter")
        )
      }
    }
  }

  test("DELETE removes chapter") {
    TestDatabase.withCleanDatabase { xa =>
      val app = ChapterRoutes
        .routes(xa, jwtAuthenticator)
        .orNotFound

      for {
        (mangaId, chapterId) <- seedChapter(xa)
        token <- jwtService.createAccessToken(1L, Moderator)

        deleteRequest = Request[IO](
          method = Method.DELETE,
          uri = chapterUri(mangaId, chapterId)
        ).putHeaders(authHeader(token))

        deleteResponse <- app.run(deleteRequest)

        getRequest = Request[IO](
          method = Method.GET,
          uri = chapterUri(mangaId, chapterId)
        )

        getResponse <- app.run(getRequest)

      } yield {
        assertEquals(deleteResponse.status, Status.NoContent)
        assertEquals(getResponse.status, Status.NotFound)
      }
    }
  }
}
