package mangareader.routes

import cats.effect.IO
import io.circe.Json
import mangareader.database.TestDatabase
import mangareader.models.UserRole
import mangareader.models.UserRole.Moderator
import mangareader.repository.MangaRepository
import mangareader.security.JwtService
import munit.CatsEffectSuite
import org.http4s.circe.CirceEntityCodec.{
  circeEntityDecoder,
  circeEntityEncoder
}
import org.http4s.headers.Authorization
import org.http4s.implicits.*
import org.http4s.{AuthScheme, Credentials, Method, Request, Status}
import org.typelevel.doobie.syntax.all.*

class MangaRoutesSuite extends CatsEffectSuite {
  private val jwtSecret =
    "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
  private val jwtService = new JwtService(jwtSecret)
  private val jwtAuthenticator = new JwtAuthenticator(jwtService)

  test("Get returns empty list when no manga exists") {
    TestDatabase.withCleanDatabase { xa =>
      val app = MangaRoutes.routes(xa, jwtAuthenticator).orNotFound
      val request = Request[IO](
        method = Method.GET,
        uri = uri"/api/manga"
      )
      for {
        response <- app.run(request)
        responseBody <- response.as[Json]
      } yield {
        assertEquals(response.status, Status.Ok)
        assertEquals(responseBody, Json.arr())
      }
    }
  }

  test("Get returns manga list") {
    TestDatabase.withCleanDatabase { xa =>
      val app = MangaRoutes.routes(xa, jwtAuthenticator).orNotFound
      val request = Request[IO](
        method = Method.GET,
        uri = uri"/api/manga"
      )
      for {
        firstId <- MangaRepository
          .insert("Berserk", Some("Dark fantasy"))
          .transact(xa)
        secondId <- MangaRepository
          .insert("Nana", None)
          .transact(xa)
        expectedJson = Json.arr(
          Json.obj(
            "id" -> Json.fromLong(firstId),
            "title" -> Json.fromString("Berserk"),
            "description" -> Json.fromString("Dark fantasy")
          ),
          Json.obj(
            "id" -> Json.fromLong(secondId),
            "title" -> Json.fromString("Nana"),
            "description" -> Json.Null
          )
        )
        getResponse <- app.run(request)
        getResponseBody <- getResponse.as[Json]
      } yield {
        assertEquals(getResponse.status, Status.Ok)
        assertEquals(getResponseBody, expectedJson)
      }
    }
  }

  test("Get manga by id returns Ok with manga") {
    TestDatabase.withCleanDatabase { xa =>
      val app = MangaRoutes.routes(xa, jwtAuthenticator).orNotFound
      for {
        firstId <- MangaRepository.insert("Berserk", None).transact(xa)
        request = Request[IO](
          method = Method.GET,
          uri = uri"/api/manga" / firstId.toString
        )
        response <- app.run(request)
        responseJson <- response.as[Json]
        expectedJson = Json.obj(
          "id" -> Json.fromLong(firstId),
          "title" -> Json.fromString("Berserk"),
          "description" -> Json.Null
        )
      } yield {
        assertEquals(response.status, Status.Ok)
        assertEquals(responseJson, expectedJson)
      }
    }
  }

  test("Get manga by id returns NotFound when manga does not exist") {
    TestDatabase.withCleanDatabase { xa =>
      val app = MangaRoutes.routes(xa, jwtAuthenticator).orNotFound
      val request = Request[IO](
        method = Method.GET,
        uri = uri"/api/manga/1"
      )
      for {
        response <- app.run(request)
      } yield {
        assertEquals(response.status, Status.NotFound)
      }
    }
  }

  test("POST manga creates manga with normalized fields") {
    TestDatabase.withCleanDatabase { xa =>
      val app = MangaRoutes
        .routes(xa, jwtAuthenticator)
        .orNotFound

      val body = Json.obj(
        "title" -> Json.fromString("  Berserk "),
        "description" -> Json.fromString(" Dark fantasy   ")
      )

      for {
        token <- jwtService.createAccessToken(1L, UserRole.Moderator)

        request = Request[IO](
          method = Method.POST,
          uri = uri"/api/manga"
        )
          .withEntity(body)
          .putHeaders(
            Authorization(
              Credentials.Token(AuthScheme.Bearer, token)
            )
          )

        response <- app.run(request)
        _ = assertEquals(response.status, Status.Created)

        id <- response.as[Long]

        getRequest = Request[IO](
          method = Method.GET,
          uri = uri"/api/manga" / id.toString
        )

        getResponse <- app.run(getRequest)
        getResponseJson <- getResponse.as[Json]

        expectedJson = Json.obj(
          "id" -> Json.fromLong(id),
          "title" -> Json.fromString("Berserk"),
          "description" -> Json.fromString("Dark fantasy")
        )

      } yield {
        assertEquals(getResponse.status, Status.Ok)
        assertEquals(getResponseJson, expectedJson)
      }
    }
  }
  test("POST manga with empty title returns BadRequest with message") {
    TestDatabase.withCleanDatabase { xa =>
      val app = MangaRoutes.routes(xa, jwtAuthenticator).orNotFound
      val body = Json.obj(
        "title" -> Json.fromString(""),
        "description" -> Json.Null
      )
      for {
        token <- jwtService.createAccessToken(1L, Moderator)
        request = Request[IO](
          method = Method.POST,
          uri = uri"/api/manga"
        )
          .withEntity(body)
          .putHeaders(
            Authorization(
              Credentials.Token(AuthScheme.Bearer, token)
            )
          )
        response <- app.run(request)
        responseString <- response.bodyText.compile.string
      } yield {
        assertEquals(response.status, Status.BadRequest)
        assertEquals(responseString, "Title cannot be empty")
      }
    }
  }
  test("POST already existing manga title returns Conflict with message") {
    TestDatabase.withCleanDatabase { xa =>
      val app = MangaRoutes.routes(xa, jwtAuthenticator).orNotFound
      val body = Json.obj(
        "title" -> Json.fromString("Berserk"),
        "description" -> Json.Null
      )
      for {
        token <- jwtService.createAccessToken(1L, UserRole.Moderator)
        request = Request[IO](
          method = Method.POST,
          uri = uri"/api/manga"
        )
          .withEntity(body)
          .putHeaders(
            Authorization(
              Credentials.Token(AuthScheme.Bearer, token)
            )
          )
        firstResponse <- app.run(request)
        secondResponse <- app.run(request)
        msg <- secondResponse.bodyText.compile.string
      } yield {
        assertEquals(firstResponse.status, Status.Created)
        assertEquals(secondResponse.status, Status.Conflict)
        assertEquals(msg, "This manga title already exists")
      }
    }
  }
  test("DELETE manga returns NoContent") {
    TestDatabase.withCleanDatabase { xa =>
      val app = MangaRoutes.routes(xa, jwtAuthenticator).orNotFound
      val body = Json.obj(
        "title" -> Json.fromString("Berserk"),
        "description" -> Json.Null
      )
      for {
        token <- jwtService.createAccessToken(1L, UserRole.Moderator)
        postRequest = Request[IO](
          method = Method.POST,
          uri = uri"/api/manga"
        ).withEntity(body)
          .putHeaders(
            Authorization(
              Credentials.Token(AuthScheme.Bearer, token)
            )
          )
        postResponse <- app.run(postRequest)
        id <- postResponse.as[Long]
        deleteRequest = Request[IO](
          method = Method.DELETE,
          uri = uri"/api/manga/" / id.toString
        ).putHeaders(
          Authorization(
            Credentials.Token(AuthScheme.Bearer, token)
          )
        )
        deleteResponse <- app.run(deleteRequest)
      } yield {
        assertEquals(postResponse.status, Status.Created)
        assertEquals(deleteResponse.status, Status.NoContent)
      }
    }
  }
  test("PUT updates existing manga and returns Ok") {
    TestDatabase.withCleanDatabase { xa =>
      val app = MangaRoutes.routes(xa, jwtAuthenticator).orNotFound
      val postBody = Json.obj(
        "title" -> Json.fromString("Berserk"),
        "description" -> Json.Null
      )
      val putBody = Json.obj(
        "title" -> Json.fromString("Nana"),
        "description" -> Json.fromString("Drama")
      )
      for {
        token <- jwtService.createAccessToken(1L, UserRole.Moderator)
        postRequest = Request[IO](
          method = Method.POST,
          uri = uri"/api/manga"
        ).withEntity(postBody)
          .putHeaders(
            Authorization(Credentials.Token(AuthScheme.Bearer, token))
          )
        postResponse <- app.run(postRequest)
        id <- postResponse.as[Long]
        getRequest = Request[IO](
          method = Method.GET,
          uri = uri"/api/manga" / id.toString
        )
        putRequest = Request[IO](
          method = Method.PUT,
          uri = uri"/api/manga" / id.toString
        ).withEntity(putBody)
          .putHeaders(
            Authorization(Credentials.Token(AuthScheme.Bearer, token))
          )
        putResponse <- app.run(putRequest)
        putResult <- app.run(getRequest)
        putResultJson <- putResult.as[Json]
        expectedJson = Json.obj(
          "id" -> Json.fromLong(id),
          "title" -> Json.fromString("Nana"),
          "description" -> Json.fromString("Drama")
        )
      } yield {
        assertEquals(postResponse.status, Status.Created)
        assertEquals(putResponse.status, Status.Ok)
        assertEquals(putResultJson, expectedJson)
      }
    }
  }
}
