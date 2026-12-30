package sammich.mcp;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import sammich.RestTests;
import sammich.TestClock;
import sammich.auth.TestTokens;
import sammich.auth.TokenKind;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Base for tests that call tools with a real MCP client, over HTTP and with a token. REST requests
 * have a session, so that both can be compared. The clock stands still.
 */
@Import(TestClock.Configuration.class)
@TestPropertySource(properties = RestTests.REAL_SECURITY)
abstract class McpTests extends RestTests {

	static final String UNKNOWN_ID = "00000000-0000-0000-0000-000000000099";

	private static final Pattern UUIDS = Pattern
		.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

	@Autowired
	TestClock clock;

	@Autowired
	ApplicationContext context;

	@Autowired
	JsonMapper json;

	String token;

	McpSyncClient client;

	private String session;

	/** Runs after the tables were emptied, because the base class comes first. */
	@BeforeEach
	void connect() {
		this.clock.set("2026-12-29T18:42:00Z");
		this.session = TestTokens.create(this.context, TokenKind.SESSION);
		this.token = TestTokens.create(this.context, TokenKind.ASSISTANT);
		this.client = McpClient
			.sync(HttpClientStreamableHttpTransport.builder("http://localhost:" + this.port)
				.endpoint("/mcp")
				.httpRequestCustomizer((request, method, endpoint, body, context) -> request.header("Authorization",
						"Bearer " + this.token))
				.build())
			.build();
		this.client.initialize();
	}

	@AfterEach
	void disconnect() {
		this.client.close();
	}

	@Override
	protected HttpRequest.Builder request(String path) {
		HttpRequest.Builder request = super.request(path);
		return path.startsWith("/api/") ? request.header("Cookie", "__Host-sammich_session=" + this.session)
			.header("X-Requested-With", "sammich") : request;
	}

	/** Sends a body to the endpoint like an MCP client. */
	HttpRequest.Builder mcp(String credential, String body) {
		return request("/mcp").header("Authorization", "Bearer " + credential)
			.header("Content-Type", "application/json")
			.header("Accept", "application/json, text/event-stream")
			.POST(BodyPublishers.ofString(body));
	}

	HttpResponse<String> raw(String body) {
		return send(mcp(this.token, body));
	}

	static String toolCall(String tool, String arguments) {
		return """
				{"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": {"name": "%s", "arguments": %s}}"""
			.formatted(tool, arguments);
	}

	CallToolResult call(String tool, String arguments) {
		try {
			// This mapper keeps the digits of the numbers.
			Map<String, Object> values = new ProtocolJson().readValue(arguments, new TypeRef<Map<String, Object>>() {
			});
			return this.client.callTool(CallToolRequest.builder(tool).arguments(values).build());
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

	/** Calls a tool successfully and returns the text of the result. */
	String callText(String tool, String arguments) {
		CallToolResult result = call(tool, arguments);
		assertThat(result.isError()).as(text(result)).isFalse();
		return text(result);
	}

	JsonNode callJson(String tool, String arguments) {
		return this.json.readTree(callText(tool, arguments));
	}

	/** Calls a tool and checks the error. Only this format may reach a client. */
	JsonNode assertError(String tool, String arguments, String code) {
		CallToolResult result = call(tool, arguments);
		String text = text(result);
		assertThat(result.isError()).as(text).isTrue();
		assertThat(text).doesNotContain("Exception", "sammich.", "org.", "java.", "SQL", "INSERT");
		JsonNode error = this.json.readTree(text);
		assertThat(error.path("code").asString()).isEqualTo(code);
		assertThat(error.path("message").asString()).isNotBlank();
		assertThat(error.propertyNames()).containsExactlyElementsOf(code.equals("VALIDATION_FAILED")
				? List.of("code", "message", "errors") : List.of("code", "message"));
		return error;
	}

	/** Calls a tool with invalid input and returns the errors as "field: message". */
	List<String> errorsOf(String tool, String arguments) {
		List<String> errors = new ArrayList<>();
		for (JsonNode error : assertError(tool, arguments, "VALIDATION_FAILED").path("errors")) {
			assertThat(error.propertyNames()).containsExactly("field", "message");
			errors.add(error.path("field").asString("null") + ": " + error.path("message").asString());
		}
		return errors;
	}

	static String text(CallToolResult result) {
		assertThat(result.structuredContent()).isNull();
		assertThat(result.content()).hasSize(1);
		return ((TextContent) result.content().getFirst()).text();
	}

	/** Replaces IDs by their order, so that results with different IDs can be compared. */
	static String withoutIds(String json) {
		List<String> ids = new ArrayList<>();
		return UUIDS.matcher(json).replaceAll((match) -> {
			if (!ids.contains(match.group())) {
				ids.add(match.group());
			}
			return "id-" + ids.indexOf(match.group());
		});
	}

	UUID createSkyr() {
		return createProduct("Skyr Natur", "G", "63", "11", "4", "0.2", "150");
	}

	void emptyMeals() {
		this.jdbcTemplate.execute("TRUNCATE meal_entry, meal_log");
	}

	int count(String table) {
		return this.jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
	}

}
