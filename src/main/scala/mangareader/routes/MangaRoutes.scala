package mangareader.routes

import cats.syntax.all.*
import cats.effect.IO
import io.circe.syntax.*
import mangareader.database.DatabaseErrors
import mangareader.repository.MangaRepository
import mangareader.requests.CreateMangaRequest
import mangareader.security.{AuthResponse, Authorization, TokenClaims}
import org.http4s.{AuthedRoutes, HttpRoutes}
import org.http4s.circe.*
import org.http4s.circe.CirceEntityCodec.circeEntityDecoder
import org.http4s.dsl.io.*
import org.typelevel.doobie.hikari.HikariTransactor
import org.typelevel.doobie.implicits.*

object MangaRoutes {
  def routes(
      xa: HikariTransactor[IO],
      jwtAuthenticator: JwtAuthenticator
  ): HttpRoutes[IO] = {
    val publicRoutes: HttpRoutes[IO] = HttpRoutes
      .of[IO] {
        case GET -> Root / "api" / "manga" / LongVar(id) =>
          MangaRepository
            .findById(id)
            .transact(xa)
            .flatMap {
              case Some(value) => Ok(value.asJson)
              case None        => NotFound("sorry we don't have that manga yet ^^'")
            }

        case GET -> Root / "api" / "manga" =>
          MangaRepository.findAll
            .transact(xa)
            .flatMap(list => Ok(list.asJson))
      }

    val protectedRoutes: AuthedRoutes[TokenClaims, IO] =
      AuthedRoutes.of[TokenClaims, IO] {
        case request @ POST -> Root / "api" / "manga" as claims =>
          Authorization.moderatorOnly(claims) {
            request.req
              .attemptAs[CreateMangaRequest]
              .value
              .flatMap {
                case Left(error) => BadRequest(error.message)
                case Right(mangaRequest) =>
                  CreateMangaRequest.validate(mangaRequest) match {
                    case Right(trimmedMangaRequest) =>
                      MangaRepository
                        .insert(
                          trimmedMangaRequest.title,
                          trimmedMangaRequest.description
                        )
                        .transact(xa)
                        .attempt
                        .flatMap {
                          case Right(id) => Created(id.asJson)
                          case Left(error)
                              if DatabaseErrors.isDuplicateMangaTitle(error) =>
                            Conflict("This manga title already exists")

                          case Left(error) =>
                            IO.raiseError(error)
                        }
                    case Left(msg) => BadRequest(msg)
                  }
              }
          }

        case DELETE -> Root / "api" / "manga" / LongVar(id) as claims =>
          Authorization.moderatorOnly(claims) {
            MangaRepository
              .delete(id)
              .transact(xa)
              .flatMap {
                case 0 => NotFound("Manga not found")
                case _ => NoContent()
              }
          }

        case request @ PUT -> Root / "api" / "manga" / LongVar(id) as claims =>
          Authorization.moderatorOnly(claims) {
            request.req
              .attemptAs[CreateMangaRequest]
              .value
              .flatMap {
                case Right(data) =>
                  CreateMangaRequest.validate(data) match {
                    case Right(validData) =>
                      MangaRepository
                        .update(id, validData.title, validData.description)
                        .transact(xa)
                        .attempt
                        .flatMap {
                          case Right(0) => NotFound("Manga not found")

                          case Right(_) => Ok("Manga updated")

                          case Left(error)
                              if DatabaseErrors.isDuplicateMangaTitle(error) =>
                            Conflict("This manga title already exists")

                          case Left(error) =>
                            IO.raiseError(error)
                        }
                    case Left(msg) => BadRequest(msg)
                  }
                case Left(error) => BadRequest(error.message)
              }
          }
      }

    val authenticatedRoutes: HttpRoutes[IO] =
      jwtAuthenticator.middleware(protectedRoutes)

    val unauthorizedRoutes: HttpRoutes[IO] =
      HttpRoutes.of[IO] {
        case POST -> Root / "api" / "manga" =>
          AuthResponse.unauthorized

        case PUT -> Root / "api" / "manga" / LongVar(_) =>
          AuthResponse.unauthorized

        case DELETE -> Root / "api" / "manga" / LongVar(_) =>
          AuthResponse.unauthorized
      }

    publicRoutes <+> authenticatedRoutes <+> unauthorizedRoutes
  }
}
