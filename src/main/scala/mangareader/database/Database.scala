package mangareader.database

import cats.effect.{IO, Resource}
import com.zaxxer.hikari.HikariConfig
import org.typelevel.doobie.hikari.HikariTransactor

object Database {
  private def createHikariConfig(): HikariConfig = {
    val config = new HikariConfig() // а можно без new?

    config.setDriverClassName("org.postgresql.Driver")
    config.setJdbcUrl("jdbc:postgresql://localhost:5432/manga_db")
    config.setUsername("postgres")
    config.setPassword(
      sys.env.getOrElse(
        "DB_PASSWORD",
        throw new IllegalStateException("DB_PASSWORD is not set")
      )
    )

    config.setMaximumPoolSize(5)

    config
  }
  val transactor: Resource[IO, HikariTransactor[IO]] =
    for {
      config <- Resource.eval(IO.delay(createHikariConfig()))
      xa <- HikariTransactor.fromHikariConfig[IO](config)
    } yield xa
}