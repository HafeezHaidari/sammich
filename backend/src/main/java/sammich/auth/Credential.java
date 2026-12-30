package sammich.auth;

import java.util.UUID;

/**
 * The valid credential of the current request. Controllers get it with @AuthenticationPrincipal.
 *
 * @param id ID of the access token
 */
public record Credential(UUID id, TokenKind kind) {
}
