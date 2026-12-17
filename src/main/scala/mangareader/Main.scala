package mangareader

import cats.effect.{IO, IOApp}
import com.comcast.ip4s.*
import mangareader.database.Database
import mangareader.routes.ApiRoutes
import mangareader.storage.FileStorage
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.implicits.*
import security.JwtService

object Main extends IOApp.Simple {
  val jwtService = new JwtService(
    sys.env("JWT_SECRET")
  )

  override def run: IO[Unit] = {
    val storage = new FileStorage(
      java.nio.file.Paths.get(sys.env("MANGA_STORAGE_PATH"))
    )

    Database.transactor(
      jdbcUrl = sys.env.getOrElse(
        "DB_URL",
        "jdbc:postgresql://localhost:5432/manga_db"
      ),
      username = sys.env.getOrElse("DB_USER", "postgres"),
      password = sys.env("DB_PASSWORD")
    ).use { xa =>
      EmberServerBuilder
        .default[IO]
        .withHost(ipv4"127.0.0.1")
        .withPort(port"8080")
        .withHttpApp(
          ApiRoutes.routes(xa, storage, jwtService).orNotFound
        )
        .build
        .use(_ => IO.never[Unit])
    }
  }
}