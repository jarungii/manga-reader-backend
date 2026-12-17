
package mangareader.database

import cats.effect.{IO, Resource}
import com.zaxxer.hikari.HikariConfig
import org.typelevel.doobie.hikari.HikariTransactor

object Database {

  def transactor(
                  jdbcUrl: String,
                  username: String,
                  password: String
                ): Resource[IO, HikariTransactor[IO]] =

    for {
      config <- Resource.eval(IO.delay {
        val config = new HikariConfig()

        config.setDriverClassName("org.postgresql.Driver")
        config.setJdbcUrl(jdbcUrl)
        config.setUsername(username)
        config.setPassword(password)
        config.setMaximumPoolSize(5)

        config
      })

      xa <- HikariTransactor.fromHikariConfig[IO](config)

    } yield xa
}
