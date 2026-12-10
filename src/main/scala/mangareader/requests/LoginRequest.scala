package mangareader.requests

import cats.data.ValidatedNec
import cats.syntax.all.*
import io.circe.Decoder
import io.circe.generic.semiauto.deriveDecoder
import java.util.Locale


case class LoginRequest(email: String, password: String) {
  def validate: ValidatedNec[String, LoginRequest] = {
    val normalizedEmail: String = email.trim.toLowerCase(Locale.ROOT)
    val emailValidation: ValidatedNec[String, String] = 
      if (normalizedEmail.nonEmpty) normalizedEmail.validNec[String]
      else "Email must not be empty".invalidNec[String]
    val passwordValidation: ValidatedNec[String, String] = {
      if (password.nonEmpty) password.validNec[String]
      else ("password must not be empty").invalidNec[String]
    }
    (emailValidation, passwordValidation).mapN(LoginRequest.apply)
  }

}
object LoginRequest {
  given Decoder[LoginRequest] = deriveDecoder[LoginRequest]
}