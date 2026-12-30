package sammich.auth;

/** @param token the value. It exists only here, because the database stores its hash. */
record CreatedToken(String token, AccessToken accessToken) {
}
