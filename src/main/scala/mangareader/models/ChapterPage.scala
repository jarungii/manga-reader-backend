package mangareader.models

case class ChapterPage(chapterId: Long,
                       pageNumber: Int,
                       storageKey: String,
                       contentType: String,
                       fileSize: Long
                      )