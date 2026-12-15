package mangareader.routes

import cats.effect.IO
import cats.syntax.semigroupk.*
import mangareader.security.JwtService
import mangareader.storage.FileStorage
import org.http4s.HttpRoutes
import org.typelevel.doobie.hikari.HikariTransactor

object ApiRoutes {

  def routes(
              xa: HikariTransactor[IO],
              storage: FileStorage, jwtService: JwtService
            ): HttpRoutes[IO] = {
    val jwtAuthenticator = new JwtAuthenticator(jwtService)

    AuthRoutes.routes(xa, jwtService) <+>
      MangaRoutes.routes(xa, jwtAuthenticator) <+>
      ChapterRoutes.routes(xa, jwtAuthenticator) <+>
      ChapterPageRoutes.routes(xa, storage, jwtAuthenticator)
  }

}