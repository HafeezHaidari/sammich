package sammich.auth;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** No proxy is configured. On this platform, Spring Boot would trust forwarded headers by default. */
@TestPropertySource(properties = "spring.main.cloud-platform=kubernetes")
class RateLimitTests extends AuthTests {

	private static final String WRONG = "{\"password\": \"wrong password\"}";

	private static final String RIGHT = "{\"password\": \""
			+ OWNER_PASSWORD.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}";

	private HttpResponse<String> invalidToken() {
		return send(bearer(TODAY, UNKNOWN_TOKEN).GET());
	}

	private HttpResponse<String> attempt(String kind) {
		return switch (kind) {
			case "password" -> post(LOGIN, WRONG);
			case "token" -> invalidToken();
			case "session" -> send(session(TODAY, UNKNOWN_TOKEN).GET());
			// Rejected by the firewall, not by the filters.
			case "path" -> send(bearer("/api//v1", UNKNOWN_TOKEN).GET());
			default -> throw new IllegalArgumentException(kind);
		};
	}

	private void assertUnauthorizedAttempt(String kind) {
		HttpResponse<String> response = attempt(kind);
		if (kind.equals("session")) {
			assertUnauthorizedWithoutSession(response);
		}
		else {
			assertUnauthorized(response);
		}
	}

	private void assertRateLimitedAttempt(String kind, long seconds) {
		HttpResponse<String> response = attempt(kind);
		if (kind.equals("session")) {
			assertRateLimitedWithoutSession(response, seconds);
		}
		else {
			assertRateLimited(response, seconds);
		}
	}

	private void block() {
		for (int i = 0; i < 10; i++) {
			assertUnauthorized(invalidToken());
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "password", "token", "session", "path" })
	void blocksAfterTenFailuresUntil15MinutesAfterFirst(String kind) {
		assertUnauthorizedAttempt(kind);
		this.clock.set("2026-12-29T18:45:00Z");
		for (int i = 0; i < 9; i++) {
			assertUnauthorizedAttempt(kind);
		}

		assertRateLimitedAttempt(kind, 720);
		this.clock.set("2026-12-29T18:56:59Z");
		assertRateLimitedAttempt(kind, 1);
		this.clock.set("2026-12-29T18:57:00Z");
		assertUnauthorizedAttempt(kind);
	}

	@Test
	void validCredentialsWorkFromBlockedAddress() {
		String widget = credential(TokenKind.WIDGET);
		String session = credential(TokenKind.SESSION);
		block();

		for (int i = 0; i < 12; i++) {
			assertThat(send(bearer(TODAY, widget).GET()).statusCode()).isEqualTo(200);
			assertThat(send(session(TODAY, session).GET()).statusCode()).isEqualTo(200);
		}
		assertProblem(send(bearer(TOKENS, widget).GET()), 403, "FORBIDDEN");
		assertRateLimited(invalidToken(), 900);
	}

	@Test
	void everyLoginFromBlockedAddressIsRejected() throws Exception {
		block();

		for (String body : List.of(RIGHT, WRONG, "{", "", RIGHT + " ".repeat(70_000))) {
			assertRateLimited(post(LOGIN, body), 900);
		}
		assertThat(this.jdbcTemplate.queryForObject("SELECT count(*) FROM access_token", Integer.class)).isZero();
		// The body is announced but never sent, so an answer proves that nobody waited for it.
		assertThat(raw("POST " + LOGIN + " HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/json\r\n"
				+ "Content-Length: 1000\r\n\r\n"))
			.startsWith("HTTP/1.1 429");
		this.clock.set("2026-12-29T18:57:00Z");
		assertThat(post(LOGIN, RIGHT).statusCode()).isEqualTo(200);
	}

	@Test
	void requestsWithoutCredentialAreNotCounted() {
		for (int i = 0; i < 12; i++) {
			assertUnauthorized(get(TODAY));
			assertUnauthorized(post("/mcp", "{}"));
			assertUnauthorized(send(request(TODAY).header("Cookie", "other=x").GET()));
			assertUnauthorized(send(request(TODAY).header("Authorization", "Basic dXNlcjpwYXNzd29yZA==").GET()));
			assertProblem(get("/"), 404, "NOT_FOUND");
			assertProblem(post(LOGIN, "{}"), 400, "VALIDATION_FAILED");
		}
		for (int i = 0; i < 10; i++) {
			assertUnauthorized(invalidToken());
		}

		assertRateLimited(invalidToken(), 900);
		assertUnauthorized(get(TODAY));
		assertProblem(get("/"), 404, "NOT_FOUND");
	}

	@Test
	void successfulLoginDoesNotResetCounter() {
		for (int i = 0; i < 9; i++) {
			assertUnauthorized(post(LOGIN, WRONG));
		}
		assertThat(post(LOGIN, RIGHT).statusCode()).isEqualTo(200);
		assertUnauthorized(post(LOGIN, WRONG));

		assertRateLimited(post(LOGIN, WRONG), 900);
	}

	@Test
	void passwordsAndTokensShareCounter() {
		for (String kind : List.of("password", "token", "session", "path", "password", "token", "session", "path",
				"password", "token")) {
			assertUnauthorizedAttempt(kind);
		}

		for (String kind : List.of("password", "token", "session", "path")) {
			assertRateLimitedAttempt(kind, 900);
		}
	}

	@Test
	void simultaneousLoginsDoNotExceedLimit() throws Exception {
		List<Integer> statuses = new ArrayList<>();
		CountDownLatch start = new CountDownLatch(1);
		try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			List<Future<HttpResponse<String>>> logins = new ArrayList<>();
			for (int i = 0; i < 50; i++) {
				logins.add(executor.submit(() -> {
					start.await();
					return post(LOGIN, WRONG);
				}));
			}
			start.countDown();
			for (Future<HttpResponse<String>> login : logins) {
				statuses.add(login.get().statusCode());
			}
		}

		assertThat(statuses).filteredOn((status) -> status == 401).hasSize(10);
		assertThat(statuses).filteredOn((status) -> status == 429).hasSize(40);
	}

	@Test
	void forgedHeadersDoNotHelpWithoutProxy() {
		for (int i = 0; i < 10; i++) {
			assertUnauthorized(send(forged("192.0.2." + i)));
		}

		assertRateLimited(send(forged("192.0.2.99")), 900);
	}

	private HttpRequest.Builder forged(String address) {
		return bearer(TODAY, UNKNOWN_TOKEN).header("X-Forwarded-For", address)
			.header("X-Real-IP", address)
			.header("Forwarded", "for=" + address)
			.GET();
	}

}
