package mangareader.requests

import io.circe.Decoder
import io.circe.generic.semiauto.deriveDecoder
import org.postgresql.util.PSQLException

case class CreateMangaRequest (title: String, description: Option[String])

object CreateMangaRequest {
  given decoder: Decoder[CreateMangaRequest] = deriveDecoder[CreateMangaRequest]

  def validate(request: CreateMangaRequest): Either[String, CreateMangaRequest] = {
    if (request.title.trim.isEmpty) Left("Title cannot be empty")
    else Right(request.copy(title = request.title.trim, description =
      request.description.map(_.trim).filter(_.nonEmpty)))
  }
}