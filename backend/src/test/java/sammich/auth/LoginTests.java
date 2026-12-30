package sammich.auth;

import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class LoginTests extends AuthTests {

	@Autowired
	private JsonMapper jsonMapper;

	private HttpResponse<String> login(String password) {
		return post(LOGIN, this.jsonMapper.writeValueAsString(Map.of("password", password)));
	}

	/** The password of the tests contains non-ASCII characters, quotes, a backslash and ${x}. */
	@Test
	void rightPasswordStartsSession() {
		assertThat(StandardCharsets.US_ASCII.newEncoder().canEncode(OWNER_PASSWORD)).isFalse();

		HttpResponse<String> response = login(OWNER_PASSWORD);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("{\"expiresAt\":\"2027-06-27T18:42:00Z\"}");
		String session = sessionOf(response);
		assertThat(session).matches("sammich_[A-Za-z0-9_-]{43}");
		assertThat(send(session(TODAY, session).GET()).statusCode()).isEqualTo(200);
		Map<String, Object> stored = this.jdbcTemplate.queryForMap("SELECT * FROM access_token");
		assertThat(stored).containsEntry("kind", "SESSION").containsEntry("label", "Dashboard");
		assertThat(stored.toString()).doesNotContain(session);
	}

	@Test
	void cookieHasAllAttributes() {
		HttpResponse<String> response = login(OWNER_PASSWORD);

		assertThat(attributes(response)).containsExactlyInAnyOrder("__Host-sammich_session=" + sessionOf(response),
				"Path=/", "Max-Age=15552000", "Expires", "Secure", "HttpOnly", "SameSite=Strict");
	}

	@Test
	void logoutEndsSessionAndRemovesCookie() {
		String session = sessionOf(login(OWNER_PASSWORD));
		String other = sessionOf(login(OWNER_PASSWORD));

		HttpResponse<String> response = send(withEmptyBody(session));

		assertThat(response.statusCode()).isEqualTo(204);
		assertThat(response.body()).isEmpty();
		assertThat(attributes(response)).containsExactlyInAnyOrder("__Host-sammich_session=", "Path=/", "Max-Age=0",
				"Expires", "Secure", "HttpOnly", "SameSite=Strict");
		assertUnauthorized(send(session(TODAY, session).GET()));
		assertUnauthorized(send(withEmptyBody(session)));
		assertThat(send(session(TODAY, other).GET()).statusCode()).isEqualTo(200);
	}

	private HttpRequest.Builder withEmptyBody(String session) {
		return session(LOGOUT, session).POST(BodyPublishers.noBody());
	}

	@Test
	void wrongPasswordIsUnauthorized() {
		for (String password : List.of("", " ", "wrong password", "Größe wrong 🥪", OWNER_PASSWORD + " ",
				" " + OWNER_PASSWORD, OWNER_PASSWORD.substring(1), OWNER_PASSWORD.toUpperCase(), "\u0000", "x".repeat(10_000))) {
			assertUnauthorized(login(password));
		}
		assertThat(this.jdbcTemplate.queryForObject("SELECT count(*) FROM access_token", Integer.class)).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "{", "[]", "\"text\"", "null", "{}", "{\"password\": null}", "{\"password\": 123456789012}",
			"{\"password\": [\"x\"]}", "{\"password\": \"x\", \"user\": \"x\"}", "{\"password\": \"x\", \"password\": \"y\"}" })
	void invalidBodyIsRejected(String body) {
		HttpResponse<String> response = post(LOGIN, body);

		assertProblem(response, 400, "VALIDATION_FAILED");
		assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
	}

	/** An unknown field next to the right password must not start a session. */
	@Test
	void unknownFieldIsRejectedBeforePasswordIsChecked() {
		String body = this.jsonMapper.writeValueAsString(Map.of("password", OWNER_PASSWORD, "remember", true));

		assertProblem(post(LOGIN, body), 400, "VALIDATION_FAILED");
	}

	@Test
	void otherContentTypesAreRejected() {
		assertProblem(send(request(LOGIN).header("Content-Type", "text/plain")
			.POST(BodyPublishers.ofString("{\"password\": \"x\"}"))), 415,
				"REQUEST_NOT_SUPPORTED");
	}

	@Test
	void expiredCookieAndMissingHeaderDoNotPreventLogin() {
		String body = this.jsonMapper.writeValueAsString(Map.of("password", OWNER_PASSWORD));

		assertThat(send(withJson(withCookie(LOGIN, UNKNOWN_TOKEN), "POST", body)).statusCode()).isEqualTo(200);
	}

	private static String sessionOf(HttpResponse<String> response) {
		return attributes(response).getFirst().substring("__Host-sammich_session=".length());
	}

	/** The date of "Expires" comes from the system clock, so only its name is returned. */
	private static List<String> attributes(HttpResponse<String> response) {
		List<String> cookies = response.headers().allValues("Set-Cookie");
		assertThat(cookies).hasSize(1);
		return List.of(cookies.getFirst().replaceAll("Expires=[^;]*", "Expires").split("; "));
	}

}
