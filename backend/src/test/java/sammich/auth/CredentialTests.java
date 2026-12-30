package sammich.auth;

import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class CredentialTests extends AuthTests {

	@ParameterizedTest
	@EnumSource(names = { "SHORTCUT", "WIDGET" })
	void revokedAndExpiredTokensAreInvalid(TokenKind kind) {
		String revoked = credential(kind);
		String expired = credential(kind);
		assertThat(send(bearer(TODAY, revoked).GET()).statusCode()).isEqualTo(200);
		this.jdbcTemplate.update("UPDATE access_token SET revoked_at = now() WHERE token_hash = ?", hash(revoked));
		assertThat(send(bearer(TODAY, expired).GET()).statusCode()).isEqualTo(200);
		this.jdbcTemplate.update("UPDATE access_token SET expires_at = '2026-12-29T18:42:00Z' WHERE token_hash = ?",
				hash(expired));

		assertUnauthorized(send(bearer(TODAY, revoked).GET()));
		assertUnauthorized(send(bearer(TODAY, expired).GET()));
	}

	@Test
	void sessionEndsAfter180Days() {
		String session = credential(TokenKind.SESSION);

		this.clock.set("2027-06-27T18:41:59Z");
		assertThat(send(session(TODAY, session).GET()).statusCode()).isEqualTo(200);
		this.clock.set("2027-06-27T18:42:00Z");
		assertUnauthorizedWithoutSession(send(session(TODAY, session).GET()));
	}

	@Test
	void malformedAuthorizationIsInvalid() throws Exception {
		String token = credential(TokenKind.WIDGET);
		for (String value : List.of("", "Bearer", "Bearer ", token, "Basic " + token, "Token " + token,
				"Bearer " + token + " x", "Bearer " + token + "A", "Bearer " + token.substring(0, token.length() - 1),
				"Bearer " + token.substring("sammich_".length()), "Bearer " + UNKNOWN_TOKEN, "Bearer " + hash(token),
				"Bearer \"" + token + "\"", "Bearer Gr\u00fc\u00dfe", "Bearer \u0085", "Bearer ' OR true --")) {
			assertThat(raw("GET " + TODAY + " HTTP/1.1\r\nHost: localhost\r\nAuthorization: " + value + "\r\n\r\n"))
				.as(value)
				.startsWith("HTTP/1.1 401")
				.contains("\"code\":\"UNAUTHORIZED\"");
		}
		String twice = "Authorization: Bearer " + token + "\r\n";
		assertThat(raw("GET " + TODAY + " HTTP/1.1\r\nHost: localhost\r\n" + twice + twice + "\r\n"))
			.startsWith("HTTP/1.1 401");
		assertThat(raw("GET " + TODAY + " HTTP/1.1\r\nHost: localhost\r\n" + twice + "\r\n")).startsWith("HTTP/1.1 200");
		assertThat(send(request(TODAY).header("Authorization", "bearer " + token).GET()).statusCode()).isEqualTo(200);
	}

	@Test
	void malformedCookieIsInvalid() {
		String session = credential(TokenKind.SESSION);
		for (String cookie : List.of(UNKNOWN_TOKEN, "x", session + "A", hash(session),
				session + "; __Host-sammich_session=" + session)) {
			assertUnauthorizedWithoutSession(send(session(TODAY, cookie).GET()));
		}
		for (String cookies : List.of("__Host-sammich_session=", "sammich_session=" + session,
				"__host-sammich_session=" + session)) {
			assertUnauthorized(send(request(TODAY).header("Cookie", cookies).GET()));
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "Bearer", "Bearer " + UNKNOWN_TOKEN, "Basic dXNlcjpwYXNzd29yZA==" })
	void validCookieDoesNotRescueInvalidAuthorization(String authorization) {
		String session = credential(TokenKind.SESSION);

		assertThat(send(session(TODAY, session).GET()).statusCode()).isEqualTo(200);
		assertUnauthorized(send(session(TODAY, session).header("Authorization", authorization).GET()));
	}

	@Test
	void validTokenIsNotDisturbedByCookie() {
		String token = credential(TokenKind.SHORTCUT);

		HttpRequest.Builder request = bearer(TODAY, token).header("Cookie", "__Host-sammich_session=" + UNKNOWN_TOKEN);

		assertThat(send(request.GET()).statusCode()).isEqualTo(200);
	}

	@Test
	void sessionWorksOnlyAsCookieAndTokensOnlyAsHeader() {
		assertUnauthorized(send(bearer(TODAY, credential(TokenKind.SESSION)).GET()));
		for (TokenKind kind : List.of(TokenKind.ASSISTANT, TokenKind.SHORTCUT, TokenKind.WIDGET)) {
			assertUnauthorizedWithoutSession(send(session(TODAY, credential(kind)).GET()));
		}
	}

	@Test
	void credentialsInUrlAreIgnored() {
		String token = credential(TokenKind.WIDGET);

		assertUnauthorized(get(TODAY + "?access_token=" + token));
		assertUnauthorized(get(TODAY + "?token=" + token));
	}

	@Test
	void changesWithCookieNeedHeader() {
		String session = credential(TokenKind.SESSION);
		String path = "/api/v1/targets";

		assertThat(send(withCookie(path, session).GET()).statusCode()).isEqualTo(200);
		assertThat(send(withCookie(path, session).method("HEAD", BodyPublishers.noBody())).statusCode()).isEqualTo(200);
		assertProblem(send(withJson(withCookie(path, session), "PUT", "{\"kcal\": 1}")), 403, "FORBIDDEN");
		for (String value : List.of("", "XMLHttpRequest", "Sammich", "sammich2")) {
			HttpRequest.Builder request = withCookie(path, session).header("X-Requested-With", value);
			assertProblem(send(withJson(request, "PUT", "{\"kcal\": 1}")), 403, "FORBIDDEN");
		}
		for (String other : List.of("DELETE " + TOKENS + "/" + UNKNOWN_ID, "POST " + LOGOUT, "POST " + TOKENS)) {
			String[] parts = other.split(" ");
			assertProblem(send(withCookie(parts[1], session).method(parts[0], BodyPublishers.noBody())), 403, "FORBIDDEN");
		}
		assertThat(count("targets")).isZero();
		assertThat(send(withJson(session(path, session), "PUT", "{\"kcal\": 2200}")).statusCode()).isEqualTo(200);
	}

	/** An invalid cookie is answered like none, with and without the header. */
	@Test
	void missingHeaderDoesNotHideInvalidCookie() {
		assertUnauthorizedWithoutSession(send(withJson(withCookie("/api/v1/targets", UNKNOWN_TOKEN), "PUT", "{}")));
	}

	@Test
	void bearerTokensNeedNoHeaderAndAreStoredWithMeal() {
		CreatedToken token = this.tokens.create(new TokenInput(TokenKind.SHORTCUT, "Example"));

		assertThat(send(withJson(bearer("/api/v1/meals", token.token()), "POST", meal("example-key-1"))).statusCode())
			.isEqualTo(201);

		assertThat(this.jdbcTemplate.queryForObject("SELECT access_token_id FROM meal_log", UUID.class))
			.isEqualTo(token.accessToken().id());
	}

	@Test
	void sessionIsStoredWithMealAndReplayKeepsFirstCredential() {
		String session = credential(TokenKind.SESSION);
		UUID id = this.jdbcTemplate.queryForObject("SELECT id FROM access_token", UUID.class);
		String shortcut = credential(TokenKind.SHORTCUT);

		assertThat(send(withJson(session("/api/v1/meals", session), "POST", meal("example-key-1"))).statusCode())
			.isEqualTo(201);
		assertThat(send(withJson(bearer("/api/v1/meals", shortcut), "POST", meal("example-key-1"))).statusCode())
			.isEqualTo(200);

		assertThat(this.jdbcTemplate.queryForList("SELECT access_token_id FROM meal_log", UUID.class))
			.containsExactly(id);
	}

	@Test
	void lastUseIsWrittenEveryFiveMinutes() {
		CreatedToken token = this.tokens.create(new TokenInput(TokenKind.WIDGET, "Example"));
		UUID id = token.accessToken().id();
		assertThat(stored("last_used_at", id)).isNull();

		assertThat(lastUseAfterRequestAt("2026-12-29T19:00:00Z", token)).isEqualTo("2026-12-29T19:00:00Z");
		assertThat(lastUseAfterRequestAt("2026-12-29T19:04:59.999999Z", token)).isEqualTo("2026-12-29T19:00:00Z");
		assertThat(lastUseAfterRequestAt("2026-12-29T19:05:00Z", token)).isEqualTo("2026-12-29T19:05:00Z");
		assertThat(lastUseAfterRequestAt("2026-12-29T19:09:00Z", token)).isEqualTo("2026-12-29T19:05:00Z");
		assertThat(lastUseAfterRequestAt("2026-12-30T07:00:00Z", token)).isEqualTo("2026-12-30T07:00:00Z");
	}

	private Instant lastUseAfterRequestAt(String time, CreatedToken token) {
		this.clock.set(time);
		assertThat(send(bearer(TODAY, token.token()).GET()).statusCode()).isEqualTo(200);
		return ((Timestamp) stored("last_used_at", token.accessToken().id())).toInstant();
	}

	@Test
	void failureToWriteLastUseDoesNotFailRequest() {
		CreatedToken token = this.tokens.create(new TokenInput(TokenKind.WIDGET, "Example"));
		this.jdbcTemplate.execute("ALTER TABLE access_token ADD CONSTRAINT test_failure CHECK (last_used_at IS NULL)");
		try {
			assertThat(send(bearer(TODAY, token.token()).GET()).statusCode()).isEqualTo(200);
		}
		finally {
			this.jdbcTemplate.execute("ALTER TABLE access_token DROP CONSTRAINT test_failure");
		}
		assertThat(stored("last_used_at", token.accessToken().id())).isNull();
	}

	private int count(String table) {
		return this.jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
	}

	private static String hash(String token) {
		return HexFormat.of().formatHex(Sha256.hash(token));
	}

	private static String meal(String key) {
		return """
				{"idempotencyKey": "%s", "items": [{"estimate": {"description": "Banana", "kcal": 105, "protein": 1, \
				"carbs": 27, "fat": 0}}]}""".formatted(key);
	}

}
