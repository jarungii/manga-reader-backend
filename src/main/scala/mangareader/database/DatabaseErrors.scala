package mangareader.database

import org.postgresql.util.PSQLException

object DatabaseErrors {
  def isDuplicateMangaTitle(error: Throwable): Boolean = {
    error match {
      case e: PSQLException =>
        e.getSQLState == "23505" && Option(e.getServerErrorMessage)
          .exists(_.getConstraint == "uq_manga_title") 
      case _ => false
    }
  }

  def isDuplicateMangaChapterNum(error: Throwable): Boolean = {
    error match {
      case e: PSQLException =>
        e.getSQLState == "23505" && Option(e.getServerErrorMessage)
          .exists(_.getConstraint == "uq_chapter_manga_num")
      case _ => false
    }
  }

  def isMissingManga(error: Throwable): Boolean =
    error match {
      case e: PSQLException =>
        e.getSQLState == "23503" &&
          Option(e.getServerErrorMessage)
            .exists(_.getConstraint == "fk_manga_chapters")

      case _ => false
    }
}
