package mangareader.repository

import mangareader.models.ChapterPage
import org.typelevel.doobie.*
import org.typelevel.doobie.implicits.*


object ChapterPageRepository {
  def delete(
              chapterId: Long,
              mangaId: Long,
              pageNumber: Int
            ): ConnectionIO[Option[String]] =
    sql"""
      DELETE FROM chapter_pages p
      USING chapters c
      WHERE p.chapter_id = c.id
      AND c.id = $chapterId
      AND c.manga_id = $mangaId
      AND p.page_number = $pageNumber
      RETURNING p.storage_key
       """
      .query[String]
      .option
  
  def update(
              chapterId: Long,
              pageNumber: Int,
              storageKey: String,
              contentType: String,
              fileSize: Long
            ): ConnectionIO[Int] =
    sql"""
         UPDATE chapter_pages
         SET storage_key = $storageKey, content_type = $contentType, file_size = $fileSize
         WHERE chapter_id = $chapterId and page_number = $pageNumber
       """.update.run

  def insert(
              chapterId: Long,
              pageNumber: Int,
              storageKey: String,
              contentType: String,
              fileSize: Long
            ): ConnectionIO[Int] =
    sql"""
         INSERT INTO chapter_pages(chapter_id, page_number, storage_key, content_type, file_size)
         VALUES (
         $chapterId, $pageNumber, $storageKey, $contentType, $fileSize
         )
       """.update.run

  def findByChapterAndNumber(
                              mangaId: Long,
                              chapterId: Long,
                              pageNumber: Int
                            ): ConnectionIO[Option[ChapterPage]] =
    sql"""
        SELECT p.chapter_id,
         p.page_number,
         p.storage_key,
         p.content_type,
         p.file_size
        FROM chapter_pages p
        JOIN chapters c ON c.id = p.chapter_id
        WHERE c.manga_id = $mangaId AND c.id = $chapterId and p.page_number = $pageNumber
         """.query[ChapterPage].option

  def findPageNumbers(
                       mangaId: Long,
                       chapterId: Long
                     ): ConnectionIO[List[Int]] =
    sql"""
             SELECT p.page_number
             FROM chapter_pages p
             JOIN chapters c ON c.id = p.chapter_id
             WHERE c.manga_id = $mangaId AND c.id = $chapterId
             ORDER BY p.page_number
           """.query[Int].to[List]

}
