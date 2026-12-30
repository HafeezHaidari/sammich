package sammich.auth;

import java.net.Socket;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import sammich.RestTests;
import sammich.TestClock;

import static org.assertj.core.api.Assertions.assertThat;

/** Base for tests with the real security rules. The clock stands still. */
@Import(TestClock.Configuration.class)
@TestPropertySource(properties = RestTests.REAL_SECURITY)
abstract class AuthTests extends RestTests {

	static final String LOGIN = "/api/v1/auth/login";

	static final String LOGOUT = "/api/v1/auth/logout";

	static final String TOKENS = "/api/v1/tokens";

	static final String TODAY = "/api/v1/summary/today";

	static final String UNKNOWN_ID = "00000000-0000-0000-0000-000000000099";

	/** Has the right format, but was never created. */
	static final String UNKNOWN_TOKEN = "sammich_AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";

	@Autowired
	TestClock clock;

	@Autowired
	AccessTokenService tokens;

	@BeforeEach
	void setClock() {
		this.clock.set("2026-12-29T18:42:00Z");
	}

	/** Creates a credential of this kind and returns its value. */
	String credential(TokenKind kind) {
		return ((kind == TokenKind.SESSION) ? this.tokens.login(OWNER_PASSWORD).orElseThrow()
				: this.tokens.create(new TokenInput(kind, "Example"))).token();
	}

	HttpRequest.Builder bearer(String path, String token) {
		return request(path).header("Authorization", "Bearer " + token);
	}

	/** A request like those of the dashboard. */
	HttpRequest.Builder session(String path, String session) {
		return withCookie(path, session).header("X-Requested-With", "sammich");
	}

	HttpRequest.Builder withCookie(String path, String session) {
		return request(path).header("Cookie", "__Host-sammich_session=" + session);
	}

	static HttpRequest.Builder withJson(HttpRequest.Builder request, String method, String json) {
		return request.header("Content-Type", "application/json").method(method, BodyPublishers.ofString(json));
	}

	void assertUnauthorized(HttpResponse<String> response) {
		assertProblem(response, 401, "UNAUTHORIZED");
		assertThat(response.headers().allValues("WWW-Authenticate")).containsExactly("Bearer");
		assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
	}

	/** For a request whose cookie is not a valid session. */
	void assertUnauthorizedWithoutSession(HttpResponse<String> response) {
		assertProblem(response, 401, "UNAUTHORIZED");
		assertThat(response.headers().allValues("WWW-Authenticate")).containsExactly("Bearer");
		assertCookieRemoved(response);
	}

	void assertRateLimitedWithoutSession(HttpResponse<String> response, long seconds) {
		assertProblem(response, 429, "RATE_LIMITED");
		assertThat(response.headers().allValues("Retry-After")).containsExactly(String.valueOf(seconds));
		assertCookieRemoved(response);
	}

	void assertCookieRemoved(HttpResponse<String> response) {
		assertThat(cookieAttributes(response)).containsExactlyInAnyOrder("__Host-sammich_session=", "Path=/",
				"Max-Age=0", "Expires", "Secure", "HttpOnly", "SameSite=Strict");
	}

	/** The date of "Expires" comes from the system clock, so only its name is returned. */
	static List<String> cookieAttributes(HttpResponse<String> response) {
		List<String> cookies = response.headers().allValues("Set-Cookie");
		assertThat(cookies).hasSize(1);
		return List.of(cookies.getFirst().replaceAll("Expires=[^;]*", "Expires").split("; "));
	}

	Object stored(String column, UUID id) {
		return this.jdbcTemplate.queryForMap("SELECT * FROM access_token WHERE id = ?", id).get(column);
	}

	/** Sends the text as it is and returns the answer, for requests that Java's HTTP client refuses. */
	String raw(String request) throws Exception {
		try (Socket socket = new Socket("localhost", this.port)) {
			// Fails instead of waiting if the server expects more than it got.
			socket.setSoTimeout(10_000);
			socket.getOutputStream().write(request.getBytes(StandardCharsets.ISO_8859_1));
			byte[] answer = new byte[4096];
			int length = socket.getInputStream().read(answer);
			return new String(answer, 0, Math.max(length, 0), StandardCharsets.UTF_8);
		}
	}

}
