package mangareader.routes

import cats.effect.{IO, ParallelF}
import io.circe.Json
import mangareader.database.TestDatabase
import mangareader.models.UserRole
import mangareader.security.JwtService
import munit.CatsEffectSuite
import org.http4s.{Method, Request, Status}
import org.http4s.implicits.*
import org.http4s.circe.CirceEntityCodec.circeEntityEncoder
import org.http4s.circe.CirceEntityCodec.circeEntityDecoder

class AuthRoutesSuite extends CatsEffectSuite {
  private val jwtSecret =
    "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="

  private val jwtService = new JwtService(jwtSecret)

  test("Registration creates a new user") {
    TestDatabase.withCleanDatabase { xa =>
      val app =
        AuthRoutes.routes(xa, jwtService).orNotFound

      val body = Json.obj(
        "username" -> Json.fromString("alice"),
        "email" -> Json.fromString("alice@example.com"),
        "password" -> Json.fromString("secretPassword123")
      )

      val request = Request[IO](
        method = Method.POST,
        uri = uri"/api/auth/register"
      ).withEntity(body)

      for {
        response <- app.run(request)
      } yield {
        assertEquals(response.status, Status.Created)
      }
    }
  }
  test("Registration with existing username returns Conflict") {
    TestDatabase.withCleanDatabase { xa =>
      val app = AuthRoutes
        .routes(xa, jwtService)
        .orNotFound

      val aliceBody = Json.obj(
        "username" -> Json.fromString("alice"),
        "email" -> Json.fromString("alice@example.com"),
        "password" -> Json.fromString("secretPassword123")
      )
      val bobBody = Json.obj(
        "username" -> Json.fromString("alice"),
        "email" -> Json.fromString("bob@example.com"),
        "password" -> Json.fromString("secretPassword123")
      )

      val aliceRequest = Request[IO](
        method = Method.POST,
        uri = uri"/api/auth/register"
      ).withEntity(aliceBody)

      val bobRequest = Request[IO](
        method = Method.POST,
        uri = uri"/api/auth/register"
      ).withEntity(bobBody)

      for {
        aliceResponse <- app.run(aliceRequest)
        bobResponse <- app.run(bobRequest)
      } yield {
        assertEquals(aliceResponse.status, Status.Created)
        assertEquals(bobResponse.status, Status.Conflict)
      }
    }
  }

  test("Registration with existing email returns Conflict") {
    TestDatabase.withCleanDatabase { xa =>
      val app = AuthRoutes.routes(xa, jwtService).orNotFound

      val aliceBody = Json.obj(
        "username" -> Json.fromString("alice"),
        "email" -> Json.fromString("alice@example.com"),
        "password" -> Json.fromString("secretPassword123")
      )
      val bobBody = Json.obj(
        "username" -> Json.fromString("Bob"),
        "email" -> Json.fromString("alice@example.com"),
        "password" -> Json.fromString("secretPassword123")
      )

      val aliceRequest = Request[IO](
        method = Method.POST,
        uri = uri"/api/auth/register"
      ).withEntity(aliceBody)

      val bobRequest = Request[IO](
        method = Method.POST,
        uri = uri"/api/auth/register"
      ).withEntity(bobBody)

      for {
        aliceResponse <- app.run(aliceRequest)
        bobResponse <- app.run(bobRequest)
      } yield {
        assertEquals(aliceResponse.status, Status.Created)
        assertEquals(bobResponse.status, Status.Conflict)
      }
    }
  }

  test("Login with valid credentials returns access token") {
    TestDatabase.withCleanDatabase { xa =>
      val app = AuthRoutes.routes(xa, jwtService).orNotFound
      val registerBody = Json.obj(
        "username" -> Json.fromString("alice"),
        "email" -> Json.fromString("alice@example.com"),
        "password" -> Json.fromString("secretPassword123")
      )
      val loginBody = Json.obj(
        "email" -> Json.fromString("alice@example.com"),
        "password" -> Json.fromString("secretPassword123")
      )

      val registerRequest = Request[IO](
        method = Method.POST,
        uri = uri"/api/auth/register"
      ).withEntity(registerBody)

      val loginRequest = Request[IO](
        method = Method.POST,
        uri = uri"/api/auth/login"
      ).withEntity(loginBody)

      for {
        registerResponse <- app.run(registerRequest)
        loginResponse <- app.run(loginRequest)
        loginJson <- loginResponse.as[Json]
        registerJson <- registerResponse.as[Json]
        token <- IO.fromEither(loginJson.hcursor.get[String]("accessToken"))
        registeredUserId <- IO.fromEither(registerJson.hcursor.get[Long]("id"))

        verifiedClaims <- jwtService.verifyAccessToken(token)
      } yield {
        assertEquals(registerResponse.status, Status.Created)
        assertEquals(loginResponse.status, Status.Ok)
        verifiedClaims match {
          case Right(claims) =>
            assertEquals(claims.userId, registeredUserId)
            assertEquals(claims.role, UserRole.Reader)

          case Left(error) =>
            fail(s"Expected valid JWT, got: $error")
        }
        assertEquals(
          loginJson.hcursor.get[String]("tokenType"),
          Right("Bearer")
        )
        assertEquals(
          loginJson.hcursor
            .get[Long]("expiresIn"),
          Right(1800L)
        )
      }
    }
  }

  test("Login with invalid credentials returns Unauthorized") {
    TestDatabase.withCleanDatabase { xa =>
      val app = AuthRoutes.routes(xa, jwtService).orNotFound
      val registerBody = Json.obj(
        "username" -> Json.fromString("alice"),
        "email" -> Json.fromString("alice@example.com"),
        "password" -> Json.fromString("secretPassword123")
      )
      val loginBodyWithInvalidPassword = Json.obj(
        "email" -> Json.fromString("alice@example.com"),
        "password" -> Json.fromString("invalidPassword123")
      )
      val loginBodyWithInvalidEmail = Json.obj(
        "email" -> Json.fromString("invalid@example.com"),
        "password" -> Json.fromString("secretPassword123")
      )
      val loginBodyWithBothInvalid = Json.obj(
        "email" -> Json.fromString("invalid@example.com"),
        "password" -> Json.fromString("invalidPassword123")
      )
      val registerRequest = Request[IO](
        method = Method.POST,
        uri = uri"/api/auth/register"
      ).withEntity(registerBody)

      val loginRequestInvalidPassword = Request[IO](
        method = Method.POST,
        uri = uri"/api/auth/login"
      ).withEntity(loginBodyWithInvalidPassword)
      val loginRequestInvalidEmail = Request[IO](
        method = Method.POST,
        uri = uri"/api/auth/login"
      ).withEntity(loginBodyWithInvalidEmail)

      val loginRequestBothInvalid = Request[IO](
        method = Method.POST,
        uri = uri"/api/auth/login"
      ).withEntity(loginBodyWithBothInvalid)

      for {
        registerResponse <- app.run(registerRequest)
        invalidPasswordResponse <- app.run(loginRequestInvalidPassword)
        invalidEmailResponse <- app.run(loginRequestInvalidEmail)
        invalidBothResponse <- app.run(loginRequestBothInvalid)
        invalidPasswordBody <- invalidPasswordResponse.as[String]
        invalidEmailBody <- invalidEmailResponse.as[String]
        invalidBothBody <- invalidBothResponse.as[String]
      } yield {
        assertEquals(registerResponse.status, Status.Created)
        assertEquals(Status.Unauthorized, invalidPasswordResponse.status)
        assertEquals(Status.Unauthorized, invalidEmailResponse.status)
        assertEquals(Status.Unauthorized, invalidBothResponse.status)

        assertEquals(invalidPasswordBody, "Invalid email or password")
        assertEquals(invalidEmailBody, invalidPasswordBody)
        assertEquals(invalidBothBody, invalidPasswordBody)
      }
    }
  }
  test("Registration with empty fields returns BadRequest") {
    TestDatabase.withCleanDatabase { xa =>
      val app = AuthRoutes
        .routes(xa, jwtService)
        .orNotFound
      val registerBodyIncorrect = Json.obj(
        "username" -> Json.fromString(""),
        "email" -> Json.fromString(""),
        "password" -> Json.fromString("")
      )
      val registerIncorrectRequest = Request[IO](
        method = Method.POST,
        uri = uri"/api/auth/register"
      ).withEntity(registerBodyIncorrect)

      for {
        registerIncorrectResponse <- app.run(registerIncorrectRequest)
      } yield {
        assertEquals(registerIncorrectResponse.status, Status.BadRequest)
      }
    }
  }

  test("Login with empty fields returns BadRequest") {
    TestDatabase.withCleanDatabase { xa =>
      val app = AuthRoutes
        .routes(xa, jwtService)
        .orNotFound

      val loginBody = Json.obj(
        "email" -> Json.fromString(""),
        "password" -> Json.fromString("")
      )

      val request = Request[IO](
        method = Method.POST,
        uri = uri"/api/auth/login"
      ).withEntity(loginBody)

      for {
        response <- app.run(request)
      } yield {
        assertEquals(response.status, Status.BadRequest)
      }
    }
  }

  test("Login with malformed JSON returns BadRequest") {
    TestDatabase.withCleanDatabase { xa =>
      val app = AuthRoutes
        .routes(xa, jwtService)
        .orNotFound
      val loginBody = Json.obj(
        "someWrongAttributes" -> Json.fromString("")
      )
      val request = Request[IO](
        method = Method.POST,
        uri = uri"/api/auth/login"
      ).withEntity(loginBody)
      for {
        loginResponse <- app.run(request)
      } yield {
        assertEquals(loginResponse.status, Status.BadRequest)
      }
    }
  }
}
