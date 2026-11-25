package mangareader.models

import io.circe.Encoder
import io.circe.generic.semiauto.deriveEncoder

case class Chapter(id: Long, mangaId: Long, chapterNumber: Int, title: String)

object Chapter {
  given Encoder[Chapter] = deriveEncoder[Chapter]
}