package sammich.auth;

import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** The cookie of an invalid session is removed with the 401 or 429, and by no other answer except for the logout. */
class SessionCookieRemovalTests extends AuthTests {

	/** The firewall rejects this path before any filter runs. */
	private static final String REJECTED_PATH = "/api//v1/summary/today";

	enum Invalid {

		UNKNOWN, MALFORMED, REVOKED, EXPIRED, OTHER_KIND, TWO_COOKIES

	}

	private String cookie(Invalid invalid) {
		return switch (invalid) {
			case UNKNOWN -> UNKNOWN_TOKEN;
			case MALFORMED -> "x";
			case REVOKED -> {
				String session = credential(TokenKind.SESSION);
				this.jdbcTemplate.update("UPDATE access_token SET revoked_at = created_at");
				yield session;
			}
			case EXPIRED -> {
				String session = credential(TokenKind.SESSION);
				this.jdbcTemplate.update("UPDATE access_token SET expires_at = created_at + interval '1 second'");
				this.clock.set("2026-12-29T18:42:01Z");
				yield session;
			}
			case OTHER_KIND -> credential(TokenKind.WIDGET);
			case TWO_COOKIES -> credential(TokenKind.SESSION) + "; __Host-sammich_session="
					+ credential(TokenKind.SESSION);
		};
	}

	@ParameterizedTest
	@EnumSource
	void invalidSessionIsRemovedAndCountsOnce(Invalid invalid) {
		String cookie = cookie(invalid);
		assertUnauthorizedWithoutSession(send(session(TODAY, cookie).GET()));
		for (int i = 0; i < 8; i++) {
			assertUnauthorized(send(bearer(TODAY, UNKNOWN_TOKEN).GET()));
		}

		// The tenth failure is still a 401, so the first request was counted exactly once.
		assertUnauthorizedWithoutSession(send(session(REJECTED_PATH, cookie).GET()));

		assertRateLimitedWithoutSession(send(session(TODAY, cookie).GET()), 900);
		assertRateLimitedWithoutSession(send(session(REJECTED_PATH, cookie).GET()), 900);
	}

	@Test
	void requestWithoutCookieRemovesNothing() {
		for (String path : List.of(TODAY, REJECTED_PATH)) {
			assertUnauthorized(get(path));
			assertUnauthorized(send(request(path).header("Cookie", "other=x").GET()));
			assertUnauthorized(send(session(path, "").GET()));
		}
	}

	@Test
	void requestWithAuthorizationRemovesNothing() {
		for (String path : List.of(TODAY, REJECTED_PATH)) {
			for (String authorization : List.of("", "Basic dXNlcjpwYXNzd29yZA==", "Bearer " + UNKNOWN_TOKEN)) {
				assertUnauthorized(
						send(session(path, UNKNOWN_TOKEN).header("Authorization", authorization).GET()));
			}
		}
		for (int i = 0; i < 8; i++) {
			assertUnauthorized(send(bearer(TODAY, UNKNOWN_TOKEN).GET()));
		}
		assertRateLimited(send(session(TODAY, UNKNOWN_TOKEN).header("Authorization", "Bearer " + UNKNOWN_TOKEN).GET()),
				900);
	}

	@Test
	void validSessionIsNeverRemoved() {
		String session = credential(TokenKind.SESSION);

		assertKept(send(session(TODAY, session).GET()), 200);
		assertKept(send(session(REJECTED_PATH, session).GET()), 400);
		assertKept(send(session("/api/v1/unknown", session).GET()), 403);
		assertKept(send(withCookie(LOGOUT, session).POST(BodyPublishers.noBody())), 403);
		assertKept(send(session("/api/v1/entries/" + UNKNOWN_ID, session).DELETE()), 404);
	}

	/** Logging in does not check the cookie. It could be valid, for example from another tab. */
	@Test
	void loginRemovesNothing() {
		String wrong = "{\"password\": \"wrong password\"}";
		String session = credential(TokenKind.SESSION);
		for (int i = 0; i < 10; i++) {
			assertUnauthorized(send(withJson(session(LOGIN, session), "POST", wrong)));
		}
		assertRateLimited(send(withJson(session(LOGIN, session), "POST", wrong)), 900);
	}

	@ParameterizedTest
	@ValueSource(strings = { TODAY, REJECTED_PATH })
	void failingQueryForSessionRemovesNothing(String path) {
		String session = credential(TokenKind.SESSION);
		withoutTable("access_token", () -> {
			assertKept(send(session(path, session).GET()), 500);
			assertKept(send(session(path, UNKNOWN_TOKEN).GET()), 500);
		});
		assertThat(send(session(TODAY, session).GET()).statusCode()).isEqualTo(200);
	}

	@Test
	void errorAfterValidSessionRemovesNothing() {
		String session = credential(TokenKind.SESSION);
		withoutTable("meal_entry", () -> assertKept(send(session(TODAY, session).GET()), 500));
	}

	private void withoutTable(String table, Runnable action) {
		this.jdbcTemplate.execute("ALTER TABLE " + table + " RENAME TO away");
		try {
			action.run();
		}
		finally {
			this.jdbcTemplate.execute("ALTER TABLE away RENAME TO " + table);
		}
	}

	private static void assertKept(HttpResponse<String> response, int status) {
		assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
		assertThat(response.headers().allValues("Set-Cookie")).isEmpty();
	}

}
