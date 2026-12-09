package mangareader.security

import cats.effect.IO
import de.mkammerer.argon2.{Argon2, Argon2Factory}
import de.mkammerer.argon2.Argon2Factory.Argon2Types

object PasswordHasher {
  private val argon2: Argon2 = Argon2Factory.create(Argon2Types.ARGON2id)
  private val iterations = 2
  private val memory = 19456
  private val parallelism = 1
  def hash(password: String): IO[String] = {
    IO.blocking {
      val passwordChars = password
        .toCharArray
      try {
        argon2.hash(iterations, memory, parallelism, passwordChars)
      } finally {
        argon2.wipeArray(passwordChars)
      }
    }
  }
  def verify(password: String, passwordHash: String): IO[Boolean] = {
    IO.blocking{
      val passwordChars = password
        .toCharArray
      try {
        argon2.verify(passwordHash, passwordChars)
      } finally {
        argon2.wipeArray(passwordChars)
      }
    }
  }
}
