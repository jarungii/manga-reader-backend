package mangareader.routes

import org.http4s.server.AuthMiddleware as Http4sAuthMiddleware
import cats.effect.IO
import cats.data.Kleisli
import cats.data.OptionT
import mangareader.security.{JwtService, TokenClaims}
import org.http4s.Request
import org.http4s.headers.Authorization
import org.http4s.Credentials
import org.http4s.AuthScheme

class JwtAuthenticator(jwtService: JwtService) {
  type AuthResult[A] = OptionT[IO, A]
  val authenticator: Kleisli[AuthResult, Request[IO], TokenClaims] =
    Kleisli(request => authenticate(request))

  val middleware =
    Http4sAuthMiddleware.withFallThrough(authenticator)

  def authenticate(request: Request[IO]): OptionT[IO, TokenClaims] = {
    val tokenOpt = request.headers
      .get[Authorization]
      .collect {
        case Authorization(
              Credentials.Token(AuthScheme.Bearer, token)
            ) =>
          token
      }
    for {
      token <- OptionT.fromOption(tokenOpt)
      claims <- OptionT(
        jwtService.verifyAccessToken(token).map(_.toOption)
      )
    } yield claims
  }
}
