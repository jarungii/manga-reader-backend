
package mangareader.database

import cats.effect.IO
import cats.syntax.all.*
import org.typelevel.doobie.hikari.HikariTransactor
import org.typelevel.doobie.implicits.*

object TestDatabase {

  private case class Config(
                             jdbcUrl: String,
                             username: String,
                             password: String
                           )

  private def config: IO[Config] =
    IO.delay {
      val url = sys.env("TEST_DB_URL")

      require(
        url.endsWith("/manga_reader_test"),
        "Tests must use manga_reader_test database"
      )

      Config(
        jdbcUrl = url,
        username = sys.env("TEST_DB_USER"),
        password = sys.env("TEST_DB_PASSWORD")
      )
    }

  private def clean(xa: HikariTransactor[IO]): IO[Unit] =
    sql"""
      TRUNCATE TABLE
        public.chapter_pages,
        public.chapters,
        public.manga,
        public.users
      RESTART IDENTITY CASCADE
    """.update.run.transact(xa).void

  def withCleanDatabase[A](
                            test: HikariTransactor[IO] => IO[A]
                          ): IO[A] =
    config.flatMap { cfg =>
      DatabaseMigrator.migrate(
        cfg.jdbcUrl,
        cfg.username,
        cfg.password
      ) *>
        Database.transactor(
          cfg.jdbcUrl,
          cfg.username,
          cfg.password
        ).use { xa =>
          clean(xa) *> test(xa)
        }
    }
}
