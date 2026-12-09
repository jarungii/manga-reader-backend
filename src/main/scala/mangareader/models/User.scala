package mangareader.models

import java.time.OffsetDateTime

case class User(id: Long, username: String, email: String,
                passwordHash: String, role: UserRole, createdAt: OffsetDateTime)