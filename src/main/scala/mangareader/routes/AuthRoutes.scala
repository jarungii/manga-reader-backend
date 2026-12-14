package mangareader.routes

import cats.effect.IO
import cats.syntax.all.*
import io.circe.syntax.*
import mangareader.database.DatabaseErrors
import mangareader.models.UserRole
import mangareader.repository.UserRepository
import mangareader.requests.{LoginRequest, RegisterUserRequest}
import mangareader.responses.{LoginResponse, UserResponse}
import mangareader.security.{JwtService, PasswordHasher}
import org.http4s.circe.CirceEntityCodec.{
  circeEntityDecoder,
  circeEntityEncoder
}
import org.http4s.dsl.io.*
import org.http4s.{HttpRoutes, Response, Status}
import org.typelevel.doobie.hikari.HikariTransactor
import org.typelevel.doobie.implicits.*

object AuthRoutes {
  private val expiresIn: Long = 1800
  private def invalidCredentials: IO[Response[IO]] = {
    IO.pure(
      Response[IO](status = Status.Unauthorized)
        .withEntity("Invalid email or password")
    )
  }

  def routes(xa: HikariTransactor[IO], jwtService: JwtService): HttpRoutes[IO] =
    HttpRoutes.of[IO] {
      case request @ POST -> Root / "api" / "auth" / "login" =>
        request
          .attemptAs[LoginRequest]
          .value
          .flatMap {
            case Left(decodeFailure) => BadRequest(decodeFailure.message)
            case Right(loginRequest) =>
              loginRequest.validate
                .fold(
                  errors => BadRequest(errors.toList.mkString(", ")),
                  validRequest =>
                    for {
                      response <- UserRepository
                        .findByEmail(validRequest.email)
                        .transact(xa)
                        .attempt
                        .flatMap {
                          case Left(dbError) =>
                            IO.raiseError[Response[IO]](dbError)
                          case Right(optUser) =>
                            optUser match {
                              case None => invalidCredentials
                              case Some(user) =>
                                PasswordHasher
                                  .verify(
                                    validRequest.password,
                                    user.passwordHash
                                  )
                                  .flatMap {
                                    case false => invalidCredentials
                                    case true =>
                                      for {
                                        token <- jwtService
                                          .createAccessToken(user.id, user.role)
                                        response <- Ok(
                                          LoginResponse(
                                            token,
                                            "Bearer",
                                            expiresIn
                                          ).asJson
                                        )
                                      } yield response
                                  }
                            }
                        }
                    } yield response
                )
          }
      case request @ POST -> Root / "api" / "auth" / "register" =>
        request
          .attemptAs[RegisterUserRequest]
          .value
          .flatMap {
            case Left(decodeFailure) => BadRequest(decodeFailure.message)
            case Right(registerRequest) =>
              registerRequest.validate
                .fold(
                  errors =>
                    BadRequest(
                      errors.toList
                        .mkString(", ")
                    ),
                  validRequest =>
                    for {
                      passwordHash <- PasswordHasher.hash(validRequest.password)
                      response <- UserRepository
                        .insert(
                          validRequest.username,
                          validRequest.email,
                          passwordHash
                        )
                        .transact(xa)
                        .attempt
                        .flatMap {
                          case Left(dbError)
                              if DatabaseErrors.isDuplicateUsername(dbError) =>
                            Conflict("This username is already in use")
                          case Left(dbError)
                              if DatabaseErrors.isDuplicateEmail(dbError) =>
                            Conflict("This email is already in use")
                          case Left(dbError) => IO.raiseError(dbError)
                          case Right(id) =>
                            Created(
                              UserResponse(
                                id,
                                validRequest.username,
                                validRequest.email,
                                UserRole.Reader
                              ).asJson
                            )
                        }
                    } yield response
                )
          }

    }

}
