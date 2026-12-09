package mangareader.repository

import mangareader.models.User
import mangareader.models.UserRole
import org.typelevel.doobie.*
import org.typelevel.doobie.implicits.*
import org.typelevel.doobie.postgres.implicits.*

object UserRepository {
  def insert(username: String, email: String, passwordHash: String):ConnectionIO[Long] =
    sql"""
         INSERT INTO users (username, email, password_hash)
         VALUES ($username, $email, $passwordHash)
       """.update.withUniqueGeneratedKeys[Long]("id")

  def findByEmail(email: String): ConnectionIO[Option[User]] =
    sql"""
         SELECT u.id,
         u.username,
         u.email,
         u.password_hash,
         u.role,
         u.created_at
         FROM users u
         WHERE u.email = $email
       """.query[User].option
}
