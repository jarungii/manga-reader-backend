package mangareader.routes

import cats.effect.{Concurrent, IO}
import cats.syntax.all.*
import io.circe.syntax.*
import mangareader.database.DatabaseErrors
import mangareader.repository.UserRepository
import mangareader.requests.RegisterUserRequest
import mangareader.security.PasswordHasher
import mangareader.responses.UserResponse
import mangareader.models.UserRole
import org.http4s.{HttpRoutes, Response}
import org.http4s.dsl.io.*
import org.http4s.circe.CirceEntityCodec.circeEntityDecoder
import org.http4s.circe.CirceEntityCodec.circeEntityEncoder
import org.typelevel.doobie.hikari.HikariTransactor
import org.typelevel.doobie.implicits.*

object AuthRoutes {
  def routes(xa: HikariTransactor[IO]): HttpRoutes[IO] = HttpRoutes.of[IO] {

    case request@POST -> Root / "api" / "auth" / "register" =>
      request.attemptAs[RegisterUserRequest].value.flatMap {
        case Left(decodeFailure) => BadRequest(decodeFailure.message)
        case Right(registerRequest) =>
          registerRequest.validate.fold(
            errors => BadRequest(errors.toList.mkString(", ")),
            validRequest =>
              for {
                passwordHash <- PasswordHasher.hash(validRequest.password)
                response <- UserRepository
                  .insert(validRequest.username, validRequest.email, passwordHash)
                  .transact(xa)
                  .attempt
                  .flatMap {
                    case Left(dbError) if DatabaseErrors.isDuplicateUsername(dbError) => Conflict("This username is already in use")
                    case Left(dbError) if DatabaseErrors.isDuplicateEmail(dbError) => Conflict("This email is already in use")
                    case Left(dbError) => IO.raiseError(dbError)
                    case Right(id) => Created(
                      UserResponse(
                        id,
                        validRequest.username,
                        validRequest.email,
                        UserRole.Reader
                      ).asJson)
                  }
            } yield response
          )
      }

  }

}
