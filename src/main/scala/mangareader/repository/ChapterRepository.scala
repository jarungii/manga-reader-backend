package mangareader.repository

import mangareader.models.Chapter
import org.typelevel.doobie.*
import org.typelevel.doobie.implicits.*

object ChapterRepository {
  def update(id: Long, mangaId: Long, chapterNumber: Int, title: String): ConnectionIO[Int] =
    sql"""
         update chapters
         set title = $title, manga_id = $mangaId, chapter_number = $chapterNumber
         where id = $id
       """.update.run

  def delete(id: Long): ConnectionIO[Int] =
    sql"""
           DELETE FROM chapters
           WHERE id = $id
         """.update.run

  def insert( mangaId: Long, chapterNumber: Int, title: String): ConnectionIO[Long] =
    sql"""
         insert into chapters (manga_id, chapter_number, title)
         values (
          $mangaId, $chapterNumber, $title
         )
       """.update.withUniqueGeneratedKeys[Long]("id")//забыла что это значит

  def findById(id: Long): ConnectionIO[Option[Chapter]] =
    sql"""
         select id, manga_id, chapter_number, title
         from chapters
         where id = $id
       """.query[Chapter].option

  def findByMangaId(mangaId: Long): ConnectionIO[List[Chapter]] =
    sql"""
         select id, manga_id, chapter_number, title
         from chapters
         where manga_id = $mangaId
         order by chapter_number
       """.query[Chapter].to[List]

  def findByIdAndMangaId(
                          chapterId: Long,
                          mangaId: Long
                        ): ConnectionIO[Option[Chapter]] =
    sql"""
      SELECT id, manga_id, chapter_number, title
      FROM chapters
      WHERE id = $chapterId
        AND manga_id = $mangaId
    """.query[Chapter].option

  def updateByIdAndMangaId(
                            chapterId: Long,
                            mangaId: Long,
                            chapterNumber: Int,
                            title: String
                          ): ConnectionIO[Int] =
    sql"""
      UPDATE chapters
      SET chapter_number = $chapterNumber,
          title = $title
      WHERE id = $chapterId
        AND manga_id = $mangaId
    """.update.run

  def deleteByIdAndMangaId(
                          chapterId: Long,
                          mangaId: Long,
                          ): ConnectionIO[Int] =
    sql"""
         DELETE FROM chapters
         WHERE id = $chapterId
         AND manga_id = $mangaId
       """.update.run
  
}
