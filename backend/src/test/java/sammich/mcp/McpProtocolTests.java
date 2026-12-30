package sammich.mcp;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.web.server.LocalManagementPort;

import sammich.auth.TestTokens;
import sammich.auth.TokenKind;

import static org.assertj.core.api.Assertions.assertThat;

/** Raw requests: who may use the endpoint, and what happens to requests that are not a valid tool call. */
class McpProtocolTests extends McpTests {

	private static final String MEAL = toolCall("log_meal", """
			{"items": [{"estimate": {"description": "Banana", "kcal": 105, "protein": 1.3, "carbs": 27, "fat": 0.4}}]}""");

	private static final Duration QUICK = Duration.ofSeconds(5);

	@LocalManagementPort
	private int managementPort;

	private HttpResponse<String> quick(HttpRequest.Builder request) {
		return send(request.timeout(QUICK));
	}

	@Test
	void withoutTokenNoToolRuns() {
		HttpRequest.Builder request = request("/mcp").header("Content-Type", "application/json")
			.header("Accept", "application/json, text/event-stream")
			.POST(BodyPublishers.ofString(MEAL));

		assertProblem(quick(request), 401, "UNAUTHORIZED");
		assertProblem(quick(mcp("sammich_" + "A".repeat(43), MEAL)), 401, "UNAUTHORIZED");
		assertThat(count("meal_log")).isZero();
	}

	@ParameterizedTest
	@EnumSource(value = TokenKind.class, names = { "SHORTCUT", "WIDGET" })
	void withOtherTokenNoToolRuns(TokenKind kind) {
		assertProblem(quick(mcp(TestTokens.create(this.context, kind), MEAL)), 403, "FORBIDDEN");
		assertThat(count("meal_log")).isZero();
	}

	@Test
	void withSessionNoToolRuns() {
		HttpRequest.Builder request = request("/mcp")
			.header("Cookie", "__Host-sammich_session=" + TestTokens.create(this.context, TokenKind.SESSION))
			.header("X-Requested-With", "sammich")
			.header("Content-Type", "application/json")
			.header("Accept", "application/json, text/event-stream")
			.POST(BodyPublishers.ofString(MEAL));

		assertProblem(quick(request), 403, "FORBIDDEN");
		assertThat(count("meal_log")).isZero();
	}

	@Test
	void originDecidesWhetherToolRuns() {
		assertProblem(quick(mcp(this.token, MEAL).header("Origin", "https://example.com")), 403, "FORBIDDEN");
		assertThat(count("meal_log")).isZero();

		assertThat(quick(mcp(this.token, MEAL).header("Origin", "https://claude.ai")).statusCode()).isEqualTo(200);
		assertThat(count("meal_log")).isEqualTo(1);
	}

	@Test
	void unknownMethodIsNotFound() {
		HttpResponse<String> unknown = quick(
				mcp(this.token, "{\"jsonrpc\": \"2.0\", \"id\": 7, \"method\": \"example/unknown\"}"));
		HttpResponse<String> discover = quick(
				mcp(this.token, "{\"jsonrpc\": \"2.0\", \"id\": 7, \"method\": \"server/discover\", \"params\": {}}")
					.header("MCP-Protocol-Version", "2026-07-28"));

		assertThat(unknown.statusCode()).isEqualTo(200);
		assertThat(unknown.body()).isEqualTo("""
				{"jsonrpc":"2.0","id":7,"error":{"code":-32601,"message":"Method not found: example/unknown"}}""");
		assertThat(discover.statusCode()).isEqualTo(200);
		assertThat(discover.body()).isEqualTo("""
				{"jsonrpc":"2.0","id":7,"error":{"code":-32601,"message":"Method not found: server/discover"}}""");
	}

	@ParameterizedTest
	@ValueSource(strings = { "resources/list", "prompts/list", "completion/complete", "resources/templates/list" })
	void offersOnlyTools(String method) {
		assertThat(json(quick(mcp(this.token, "{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"" + method + "\"}")))
			.path("error").path("code").intValue()).isEqualTo(-32601);
	}

	@Test
	void unknownToolIsProtocolError() {
		HttpResponse<String> response = quick(mcp(this.token, toolCall("example_tool", "{}")));

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(json(response).path("error").path("code").intValue()).isEqualTo(-32602);
		assertThat(json(response).has("result")).isFalse();
	}

	/** The SDK would answer these with the message of an exception, which names classes. */
	@ParameterizedTest
	@ValueSource(strings = { """
			{"jsonrpc": "2.0", "id": 1, "method": "tools/call"}""", """
			{"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": "x"}""", """
			{"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": {"name": "get_day", "arguments": "x"}}""", """
			{"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": {"name": "get_day", "arguments": [1]}}""", """
			{"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": {"name": {"x": 1}}}""", """
			{"jsonrpc": "2.0", "id": 1, "method": "initialize"}""", """
			{"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": [1]}""" })
	void unreadableParametersAreProtocolErrors(String body) {
		HttpResponse<String> response = quick(mcp(this.token, body));

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("""
				{"jsonrpc":"2.0","id":1,"error":{"code":-32602,"message":"The parameters are not valid."}}""");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", " ", "{", "null", "5", "\"x\"", "[]", "{}", "{\"jsonrpc\": \"2.0\", \"id\": 1}",
			"{\"jsonrpc\": \"2.0\", \"id\": null, \"method\": \"ping\"}",
			"{\"jsonrpc\": \"2.0\", \"id\": 1.5, \"method\": \"ping\"}", "{\"id\": 1, \"method\": \"ping\"}",
			"{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": 5, \"method\": 5}",
			"{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"ping\"} x",
			"{\"jsonrpc\": \"2.0\", \"id\": 1, \"result\": {}}",
			"[{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"ping\"}]" })
	void malformedMessagesAreInvalid(String body) {
		assertProblem(quick(mcp(this.token, body)), 400, "VALIDATION_FAILED");
	}

	/** REST rejects these too. The last value would otherwise win silently. */
	@Test
	void fieldSentTwiceIsInvalid() {
		assertProblem(quick(mcp(this.token, toolCall("set_targets", "{\"kcal\": 2200, \"kcal\": 1800}"))), 400,
				"VALIDATION_FAILED");
		assertThat(count("targets")).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = { "GET", "HEAD", "PUT", "PATCH", "DELETE", "OPTIONS", "PROPFIND" })
	void onlyPostIsSupported(String method) {
		HttpResponse<String> response = quick(request("/mcp").header("Authorization", "Bearer " + this.token)
			.header("Accept", "text/event-stream")
			.method(method, BodyPublishers.noBody()));

		assertThat(response.statusCode()).isEqualTo(405);
		assertThat(response.headers().allValues("Allow")).containsExactly("POST");
		if (!method.equals("HEAD")) {
			assertProblem(response, 405, "REQUEST_NOT_SUPPORTED");
		}
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			application/json                    | application/json                    | 200
			application/json                    | */*                                 | 200
			application/json                    | application/*                       | 200
			application/json                    | text/html, */*;q=0.1                | 200
			application/json                    | text/event-stream;q=0.9, application/json;q=0.1 | 200
			application/json; charset=utf-8     | text/event-stream, application/json | 200
			application/json                    | text/html                           | 406
			application/json                    | text/event-stream                   | 406
			application/json                    | */*, application/json;q=0           | 406
			application/json                    | */*;q=0                             | 406
			application/json                    | nonsense                            | 406
			text/plain                          | application/json, text/event-stream | 415
			""")
	void answersWithJsonUnlessItIsExcluded(String contentType, String accept, int status) {
		HttpResponse<String> response = quick(request("/mcp").header("Authorization", "Bearer " + this.token)
			.header("Content-Type", contentType)
			.header("Accept", accept)
			.POST(BodyPublishers.ofString("{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"ping\"}")));

		if (status == 200) {
			assertThat(response.statusCode()).isEqualTo(200);
			assertThat(response.body()).isEqualTo("{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{}}");
		}
		else {
			assertProblem(response, status, "REQUEST_NOT_SUPPORTED");
		}
	}

	@Test
	void acceptMayBeMissing() {
		HttpResponse<String> response = quick(request("/mcp").header("Authorization", "Bearer " + this.token)
			.header("Content-Type", "application/json")
			.POST(BodyPublishers.ofString(MEAL)));

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(count("meal_log")).isEqualTo(1);
	}

	@ParameterizedTest
	@ValueSource(strings = { "notifications/initialized", "notifications/cancelled", "example/unknown" })
	void notificationsAreAccepted(String method) {
		HttpResponse<String> response = quick(mcp(this.token, "{\"jsonrpc\": \"2.0\", \"method\": \"" + method + "\"}"));

		assertThat(response.statusCode()).isEqualTo(202);
		assertThat(response.body()).isEmpty();
	}

	@ParameterizedTest
	@CsvSource({ "2025-03-26, 2025-03-26", "2025-06-18, 2025-06-18", "2025-11-25, 2025-11-25", "2026-07-28, 2025-11-25" })
	void agreesOnProtocolVersion(String requested, String agreed) {
		HttpResponse<String> response = quick(mcp(this.token, """
				{"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {"protocolVersion": "%s", \
				"capabilities": {}, "clientInfo": {"name": "example", "version": "1"}}}""".formatted(requested)));

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(json(response).path("result").path("protocolVersion").asString()).isEqualTo(agreed);
		assertThat(response.headers().firstValue("Mcp-Session-Id")).isEmpty();
	}

	@Test
	void managementPortHasNoTools() {
		HttpRequest.Builder request = mcp(this.token, MEAL)
			.uri(URI.create("http://localhost:" + this.managementPort + "/mcp"));

		assertThat(quick(request).statusCode()).isEqualTo(404);
		assertThat(count("meal_log")).isZero();
	}

}
