package mangareader.requests

import cats.data.ValidatedNec
import cats.syntax.all.*
import io.circe.Decoder
import io.circe.generic.semiauto.deriveDecoder
import mangareader.requests.RegisterUserRequest.emailRegex

import scala.util.matching.Regex
import java.util.Locale

case class RegisterUserRequest(username: String, email: String, password: String) {
  def validate: ValidatedNec[String, RegisterUserRequest] = {
    val normalizedUsername = username
      .trim
    val normalizedEmail = email.trim
      .toLowerCase(Locale
        .ROOT)

    val usernameValidation: ValidatedNec[String, String] =
      if (normalizedUsername
        .length >= 3 &&
        normalizedUsername
          .length <= 50)
        normalizedUsername
          .validNec[String]
      else
        "Username must contain 3–50 characters"
          .invalidNec[String]

    val emailValidation: ValidatedNec[String, String] =
      if emailRegex.matches(normalizedEmail) &&
        normalizedEmail.length <= 254 then
        normalizedEmail.validNec[String]
      else "email is invalid".invalidNec[String]

    val passwordValidation: ValidatedNec[String, String] = {
      if (password.length >= 12 && password.length <= 128)
        password.validNec[String]
      else "password must contain 12-128 characters".invalidNec[String]
    }
    (usernameValidation,
      emailValidation,
      passwordValidation).mapN(RegisterUserRequest.apply)
  }
}

object RegisterUserRequest {
  import io.circe.Decoder
  import io.circe.generic.semiauto.*

  private val emailRegex: Regex =
    """^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}$""".r
  given Decoder[RegisterUserRequest] =
    deriveDecoder[RegisterUserRequest]
}