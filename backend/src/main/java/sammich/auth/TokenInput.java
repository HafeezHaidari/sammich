package sammich.auth;

/** Input for a new token as sent by the client. */
record TokenInput(TokenKind kind, String label) {
}
