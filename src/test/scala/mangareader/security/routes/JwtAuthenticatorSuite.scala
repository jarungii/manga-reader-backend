package mangareader.security.routes

import cats.effect.IO
import com.auth0.jwt.algorithms.Algorithm

import java.nio.charset.StandardCharsets
import java.util.Base64
import mangareader.models.UserRole
import mangareader.routes.JwtAuthenticator
import mangareader.security.{JwtService, TokenClaims}
import munit.CatsEffectSuite
import org.http4s.{AuthScheme, Credentials, Request}
import org.http4s.headers.Authorization

class JwtAuthenticatorSuite extends CatsEffectSuite {

  private val secret =
    Base64.getEncoder.encodeToString(
      "0123456789abcdef0123456789abcdef"
        .getBytes(StandardCharsets.UTF_8)
    )

  private val jwtService = new JwtService(secret)
  private val authenticator = new JwtAuthenticator(jwtService)

  private def bearerRequest(token: String): Request[IO] =
    Request[IO]().putHeaders(
      Authorization(
        Credentials.Token(AuthScheme.Bearer, token)
      )
    )

  test("Valid Bearer token authenticates user") {
    for {
      token <- jwtService.createAccessToken(1L, UserRole.Reader)
      result <- authenticator.authenticator
        .run(bearerRequest(token))
        .value
    } yield assertEquals(
      result,
      Some(TokenClaims(1L, UserRole.Reader))
    )
  }

  test("Missing Authorization header returns None") {
    val request = Request[IO]()

    authenticator.authenticator
      .run(request)
      .value
      .map(result => assertEquals(result, None))
  }

  test("Basic authentication is rejected") {
    val request = Request[IO]().putHeaders(
      Authorization(
        Credentials.Token(AuthScheme.Basic, "some-credentials")
      )
    )

    authenticator.authenticator
      .run(request)
      .value
      .map(result => assertEquals(result, None))
  }

  test("Invalid JWT is rejected") {
    authenticator.authenticator
      .run(bearerRequest("not-a-valid-jwt"))
      .value
      .map(result => assertEquals(result, None))
  }
}
