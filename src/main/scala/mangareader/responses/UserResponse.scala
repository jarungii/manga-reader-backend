package mangareader.responses

import io.circe.Encoder
import mangareader.models.UserRole

case class UserResponse(id: Long, username: String, email: String, role: UserRole)

object UserResponse {
  given Encoder[UserResponse] =  Encoder.forProduct4("id", "username", "email", "role")(user =>
    (
      user.id,
      user.username,
      user.email,
      user.role.toDb
    )
  )
}
