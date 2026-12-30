package sammich.auth;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The body of the requests is not a message, so an allowed one ends with 400. Nothing exists
 * below the endpoint, so there it ends with 404. See also {@link ProxyTests}.
 */
class OriginTests extends AuthTests {

	private HttpResponse<String> mcp(String path, String origin) {
		HttpRequest.Builder request = bearer(path, credential(TokenKind.ASSISTANT));
		if (origin != null) {
			request.header("Origin", origin);
		}
		return send(withJson(request, "POST", "{}"));
	}

	@Test
	void missingAndAllowedOriginsPass() {
		for (String path : new String[] { "/mcp", "/mcp/x" }) {
			for (String origin : new String[] { null, "https://claude.ai", "https://claude.com",
					"https://chatgpt.com", "https://gemini.google.com" }) {
				if (path.equals("/mcp")) {
					assertProblem(mcp(path, origin), 400, "VALIDATION_FAILED");
				}
				else {
					assertProblem(mcp(path, origin), 404, "NOT_FOUND");
				}
			}
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "https://example.com", "null", "", "https://claude.ai:8443", "https://claude.ai:443",
			"http://claude.ai", "https://www.claude.ai", "https://claude.ai.example.com", "https://notclaude.ai",
			"https://claude.ai/", "https://chat.openai.com", "http://chatgpt.com", "https://google.com", "https://claude.ai https://example.com", "https://sammich.example.com" })
	void otherOriginsAreForbidden(String origin) {
		assertProblem(mcp("/mcp", origin), 403, "FORBIDDEN");
		assertProblem(mcp("/mcp/x", origin), 403, "FORBIDDEN");
		assertProblem(mcp("/%6dcp", origin), 403, "FORBIDDEN");
	}

	@Test
	void secondOriginIsForbidden() {
		HttpRequest.Builder request = bearer("/mcp", credential(TokenKind.ASSISTANT)).header("Origin", "https://claude.ai")
			.header("Origin", "https://example.com");

		assertProblem(send(withJson(request, "POST", "{}")), 403, "FORBIDDEN");
	}

	@Test
	void credentialIsCheckedFirst() {
		assertUnauthorized(send(request("/mcp").header("Origin", "https://example.com").GET()));
		assertUnauthorized(send(bearer("/mcp", UNKNOWN_TOKEN).header("Origin", "https://example.com").GET()));
	}

	@Test
	void otherPathsIgnoreOrigin() {
		String widget = credential(TokenKind.WIDGET);

		assertThat(send(bearer(TODAY, widget).header("Origin", "https://example.com").GET()).statusCode()).isEqualTo(200);
		assertUnauthorized(send(withJson(request(LOGIN).header("Origin", "null"), "POST", "{\"password\": \"x\"}")));
		assertProblem(send(request("/mcpx").header("Origin", "https://example.com").GET()), 404, "NOT_FOUND");
	}

}
