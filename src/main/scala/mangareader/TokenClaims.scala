package mangareader

import mangareader.models.UserRole

case class TokenClaims (userId: Long, role: UserRole)
