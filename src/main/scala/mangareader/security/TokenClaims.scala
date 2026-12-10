package mangareader.security

import mangareader.models.UserRole

case class TokenClaims (userId: Long, role: UserRole)
