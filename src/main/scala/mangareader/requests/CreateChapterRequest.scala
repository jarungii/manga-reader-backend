package mangareader.requests

import io.circe.Decoder
import io.circe.generic.semiauto.deriveDecoder


case class CreateChapterRequest(chapterNumber: Int, title: String)

object CreateChapterRequest {
  given Decoder[CreateChapterRequest] = deriveDecoder[CreateChapterRequest]

  def validate(request: CreateChapterRequest): Either[String, CreateChapterRequest] = {
    if (request.title.trim.isEmpty)
      Left("Title cannot be empty")
    else if (request.chapterNumber < 1)
      Left("Chapter number must be a positive number")
    else
      Right(request.copy(title = request.title.trim))
  }
}
