package sammich.auth;

import java.io.ByteArrayInputStream;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class BodySizeTests extends AuthTests {

	private static final int LIMIT = 65_536;

	private static final String LOGIN_BODY = "{\"password\": \""
			+ OWNER_PASSWORD.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}";

	private static final String TARGETS = "{\"kcal\": 2200}";

	/** Fills the JSON with spaces up to this number of bytes. */
	private static BodyPublisher body(String json, int bytes, boolean chunked) {
		byte[] content = (json + " ".repeat(bytes - json.getBytes(StandardCharsets.UTF_8).length))
			.getBytes(StandardCharsets.UTF_8);
		assertThat(content).hasSize(bytes);
		// Without a known length, Java's client sends chunks.
		return chunked ? BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(content))
				: BodyPublishers.ofByteArray(content);
	}

	private HttpResponse<String> send(HttpRequest.Builder request, String method, BodyPublisher body) {
		return send(request.header("Content-Type", "application/json").method(method, body));
	}

	private void assertTooLarge(HttpResponse<String> response) {
		assertProblem(response, 413, "REQUEST_TOO_LARGE");
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void limitsBodyOfEndpoint(boolean chunked) {
		String session = credential(TokenKind.SESSION);

		assertThat(send(session("/api/v1/targets", session), "PUT", body(TARGETS, LIMIT, chunked)).statusCode())
			.isEqualTo(200);
		assertTooLarge(send(session("/api/v1/targets", session), "PUT", body(TARGETS, LIMIT + 1, chunked)));
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void limitsBodyOfLogin(boolean chunked) {
		assertThat(send(request(LOGIN), "POST", body(LOGIN_BODY, LIMIT, chunked)).statusCode()).isEqualTo(200);
		assertTooLarge(send(request(LOGIN), "POST", body(LOGIN_BODY, LIMIT + 1, chunked)));
	}

	/** Also where nobody reads the body, or its type is wrong. */
	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void limitsBodyOfEveryPath(boolean chunked) {
		String session = credential(TokenKind.SESSION);
		BodyPublisher tooLarge = body("{}", LIMIT + 1, chunked);

		assertTooLarge(send(bearer("/mcp", credential(TokenKind.ASSISTANT)), "POST", tooLarge));
		assertTooLarge(send(request("/"), "GET", tooLarge));
		assertTooLarge(send(session(LOGOUT, session), "POST", tooLarge));
		assertTooLarge(send(session(TODAY, session), "GET", tooLarge));
		assertTooLarge(send(request(LOGIN).header("Content-Type", "text/plain").POST(tooLarge)));
		assertThat(send(session(TODAY, session).GET()).statusCode()).isEqualTo(200);
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void credentialIsCheckedFirst(boolean chunked) {
		BodyPublisher tooLarge = body("{}", LIMIT + 1, chunked);

		for (String path : new String[] { "/api/v1/meals", "/api/v1/unknown", "/mcp", "/" }) {
			assertUnauthorized(send(request(path), "POST", tooLarge));
			assertUnauthorized(send(bearer(path, UNKNOWN_TOKEN), "POST", tooLarge));
		}
		assertProblem(send(bearer("/api/v1/products", credential(TokenKind.WIDGET)), "POST", tooLarge), 403, "FORBIDDEN");
	}

	/** The body is announced but not sent, so the length alone decides. */
	@Test
	void doesNotReadBodyThatIsAnnouncedAsTooLarge() throws Exception {
		for (String length : new String[] { "65537", "9999999999" }) {
			assertThat(raw("POST " + LOGIN + " HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/json\r\n"
					+ "Content-Length: " + length + "\r\n\r\n"))
				.startsWith("HTTP/1.1 413")
				.contains("\"code\":\"REQUEST_TOO_LARGE\"");
		}
	}

	@Test
	void malformedChunksAreInvalid() throws Exception {
		assertThat(raw("POST " + LOGIN + " HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/json\r\n"
				+ "Transfer-Encoding: chunked\r\n\r\nxyz\r\n"))
			.startsWith("HTTP/1.1 400")
			.contains("\"code\":\"VALIDATION_FAILED\"");
	}

}
