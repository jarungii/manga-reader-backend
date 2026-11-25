package mangareader.routes

import cats.effect.IO
import org.http4s.HttpRoutes
import org.http4s.dsl.io.*

object HealthRoutes {
  def routes: HttpRoutes[IO] = HttpRoutes.of[IO] {
    case GET -> Root / "api" / "health" =>
      Ok("Manga reader is running")
  }
}