package mangareader.repository

import mangareader.models.Manga
import org.typelevel.doobie.*
import org.typelevel.doobie.implicits.*

import mangareader.models.Chapter

object MangaRepository {
  val findAll: ConnectionIO[List[Manga]] =
    sql"select id, title, description from manga order by id".query[Manga].to[List]

  def findById(id: Long): ConnectionIO[Option[Manga]] =
    sql"""
         SELECT
         id, title, description
         FROM manga
         WHERE id = $id
       """.query[Manga].option

  def insert(title: String, description: Option[String]): ConnectionIO[Long] = {
    sql"""
         INSERT INTO manga (title, description)
         VALUES (
         $title, $description
         )
       """.update.withUniqueGeneratedKeys[Long]("id")
  }

  def update(id: Long, title: String, description: Option[String]): ConnectionIO[Int] =
    sql"""
         UPDATE manga
         SET title = $title, description = $description
         WHERE id = $id
       """.update.run


  def delete(id: Long): ConnectionIO[Int] =
    sql"""
         DELETE FROM manga
         WHERE id = $id
       """.update.run


}