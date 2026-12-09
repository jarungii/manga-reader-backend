package mangareader.routes

import cats.effect.IO
import cats.syntax.semigroupk.*
import mangareader.storage.FileStorage
import org.http4s.HttpRoutes
import org.typelevel.doobie.hikari.HikariTransactor

object ApiRoutes {

  def routes(
              xa: HikariTransactor[IO],
              storage: FileStorage
            ): HttpRoutes[IO] =

    AuthRoutes.routes(xa) <+>
      MangaRoutes.routes(xa) <+>
      ChapterRoutes.routes(xa) <+>
      ChapterPageRoutes.routes(xa, storage)

}