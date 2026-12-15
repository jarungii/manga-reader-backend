package mangareader.security

import cats.effect.IO
import org.http4s.{Header, Response, Status}
import org.typelevel.ci.CIString

object AuthResponse {
  def unauthorized: IO[Response[IO]] =
    IO.pure {
      Response[IO](status = Status.Unauthorized)
        .putHeaders(
          Header.Raw(
            CIString("WWW-Authenticate"),
            """Bearer realm="manga-reader""""
          )
        )
        .withEntity("Missing or invalid bearer token")
    }
}
