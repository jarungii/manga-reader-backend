package mangareader.database

import cats.effect.IO
import org.flywaydb.core.Flyway

object DatabaseMigrator {
  def migrate(
               jdbcUrl: String,
               username: String,
               password: String
             ): IO[Unit] =
    IO.blocking {
      Flyway.configure()
        .dataSource(jdbcUrl, username, password)
        .locations("classpath:db/migration")
        .defaultSchema("public")
        .load()
        .migrate()
      ()
    }

}
