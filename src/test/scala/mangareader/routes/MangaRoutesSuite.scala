package mangareader.routes

import mangareader.models.UserRole
import org.http4s.{AuthScheme, Credentials}
import org.http4s.headers.Authorization
import cats.effect.IO
import io.circe.Json
import mangareader.database.TestDatabase
import mangareader.models.UserRole
import mangareader.repository.MangaRepository
import mangareader.security.JwtService
import munit.CatsEffectSuite
import org.http4s.circe.CirceEntityCodec.{circeEntityDecoder, circeEntityEncoder}
import org.http4s.dsl.request
import org.http4s.headers.Authorization
import org.http4s.implicits.*
import org.http4s.{Method, Request, Status}
import org.typelevel.doobie.syntax.all.*

class MangaRoutesSuite extends CatsEffectSuite {
  private val jwtSecret =
    "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
  private val jwtService = new JwtService(jwtSecret)
  private val jwtAuthenticator = new JwtAuthenticator(jwtService)

  test("Get returns empty list when no manga exists") {
    TestDatabase.withCleanDatabase{ xa =>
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
    TestDatabase.withCleanDatabase{ xa =>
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
    TestDatabase.withCleanDatabase{ xa =>
      val app = MangaRoutes.routes(xa, jwtAuthenticator).orNotFound
      val request = Request[IO](
        method = Method
          .GET,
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
              Credentials.Token(AuthScheme
                .Bearer, token)
            )
          )

        response <- app.run(request)
        _ = assertEquals(response
          .status, Status
          .Created)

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
}
