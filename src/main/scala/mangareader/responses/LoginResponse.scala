package mangareader.responses

import io.circe.Encoder
import io.circe.generic.semiauto.deriveEncoder

case class LoginResponse(
                          accessToken: String,
                          tokenType: String,
                          expiresIn: Long
                        )

object LoginResponse {
  given Encoder[LoginResponse] = deriveEncoder
}