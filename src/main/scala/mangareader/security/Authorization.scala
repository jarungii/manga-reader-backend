package mangareader.security

import cats.effect.IO
import mangareader.models.UserRole
import mangareader.models.UserRole.Moderator
import org.http4s.Response
import org.http4s.dsl.io.*

object Authorization {
  def moderatorOnly(claims: TokenClaims)(action: => IO[Response[IO]]): IO[Response[IO]] =
    if (claims.role == Moderator) action
    else Forbidden("Moderator access required")
}
