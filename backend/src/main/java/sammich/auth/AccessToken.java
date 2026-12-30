package sammich.auth;

import java.time.Instant;
import java.util.UUID;

/** A stored token or session, without its value. */
record AccessToken(UUID id, TokenKind kind, String label, Instant createdAt, Instant lastUsedAt, Instant expiresAt) {
}
