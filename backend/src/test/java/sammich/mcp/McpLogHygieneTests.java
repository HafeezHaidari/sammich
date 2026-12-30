package sammich.mcp;

import java.net.http.HttpRequest.BodyPublishers;
import java.util.UUID;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;

/** Calls that succeed and fail in every way. No name, value, key or token may reach the log. */
@ExtendWith(OutputCaptureExtension.class)
class McpLogHygieneTests extends McpTests {

	private static final String NAME = "Zanzibarkeks";

	private static final String DESCRIPTION = "Quixotkuchen";

	private static final String KEY = "Xylophonschluessel";

	private static final String PRODUCT = """
			{"name": "%s", "brand": "%s", "basis": "G", "kcal": 735.19, "protein": 11, "carbs": 4, "fat": 0.2}"""
		.formatted(NAME, NAME);

	private static final String MEAL = """
			{"idempotencyKey": "%s", "items": [{"estimate": \
			{"description": "%s", "kcal": 8462.7, "protein": 1, "carbs": 1, "fat": 1}}]}""".formatted(KEY, DESCRIPTION);

	@Test
	void toolCallsLeaveNoDataInLog(CapturedOutput output) {
		String product = callJson("save_product", PRODUCT).path("product").path("id").asString();
		callText("save_product", PRODUCT);
		callText("search_products", "{\"query\": \"" + NAME + "\"}");
		String entry = callJson("log_meal", MEAL).path("entries").get(0).path("id").asString();
		callText("log_meal", MEAL);
		callText("log_meal", "{\"items\": [{\"productId\": \"" + product + "\", \"amount\": 735.19}]}");
		callText("get_day", "{}");
		callText("update_entry", "{\"entryId\": \"" + entry + "\", \"eatenAt\": \"2026-12-29T08:15:00\"}");
		callText("set_targets", "{\"kcal\": 8462.7}");

		// Rejected by the rules.
		assertError("log_meal", MEAL.replace("8462.7", "8463.7"), "IDEMPOTENCY_CONFLICT");
		assertError("log_meal", MEAL.replace("description", DESCRIPTION), "VALIDATION_FAILED");
		assertError("log_meal", MEAL.replace("8462.7", "\"8462.7\""), "VALIDATION_FAILED");
		assertError("log_meal", MEAL.replace("8462.7", "8462.7e1000000000"), "VALIDATION_FAILED");
		assertError("save_product", PRODUCT.replace("\"G\"", "\"" + NAME + "\""), "VALIDATION_FAILED");
		assertError("save_product", PRODUCT.replace("{", "{\"productId\": \"" + UUID.randomUUID() + "\", "), "NOT_FOUND");
		assertError("get_day", "{\"date\": \"" + NAME + "\"}", "VALIDATION_FAILED");
		assertError("delete_entry", "{\"entryId\": \"" + NAME + "\"}", "VALIDATION_FAILED");
		assertError("set_targets", "{\"" + NAME + "\": 735.19}", "VALIDATION_FAILED");

		// The database fails.
		this.jdbcTemplate.execute("ALTER TABLE meal_entry ADD CONSTRAINT test_failure CHECK (name = 'x') NOT VALID");
		try {
			CallToolResult failed = call("log_meal", MEAL.replace(KEY, KEY + "2"));
			assertThat(text(failed)).contains("INTERNAL_ERROR");
		}
		finally {
			this.jdbcTemplate.execute("ALTER TABLE meal_entry DROP CONSTRAINT test_failure");
		}

		// Shows that the capture works and that unexpected errors can still be found.
		assertThat(output).contains("Unexpected error", "(SQL state 23514)", "MealLogQueries.insertEntry");
		assertNoData(output);
	}

	@Test
	void malformedRequestsLeaveNoDataInLog(CapturedOutput output) {
		for (String body : new String[] { toolCall(NAME, MEAL), toolCall("log_meal", "\"" + DESCRIPTION + "\""),
				toolCall("log_meal", "[" + MEAL + "]"), toolCall("log_meal", MEAL).replace("tools/call", NAME),
				toolCall("log_meal", MEAL).replace("\"id\": 1, ", ""),
				toolCall("log_meal", MEAL).replace("\"id\": 1, ", "").replace("tools/call", NAME),
				"{\"jsonrpc\": \"2.0\", \"id\": \"" + KEY + "\", \"method\": \"initialize\", \"params\": {\"protocolVersion\": \""
						+ NAME + "\", \"capabilities\": {}, \"clientInfo\": {\"name\": \"" + NAME + "\", \"version\": \"1\"}}}",
				"{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"initialize\", \"params\": {\"" + NAME + "\": 1}}" }) {
			assertThat(raw(body).statusCode()).as(body).isIn(200, 202);
		}
		for (String body : new String[] { "\"" + NAME, NAME, "{\"" + NAME + "\": 735.19}", "[" + MEAL + "]",
				toolCall("log_meal", MEAL).replace("\"id\": 1", "\"id\": 735.19"),
				toolCall("log_meal", MEAL).replace("\"jsonrpc\": \"2.0\", ", ""), toolCall("log_meal", MEAL) + NAME,
				toolCall("log_meal", MEAL).replace("\"id\"", "\"" + KEY + "\": 1, \"" + KEY + "\": 1, \"id\""),
				toolCall("log_meal", MEAL.replace("8462.7", "8462.7e99999999999")),
				"{\"jsonrpc\": \"2.0\", \"id\": \"" + KEY + "\", \"result\": {\"" + NAME + "\": 1}}" }) {
			assertProblem(raw(body), 400, "VALIDATION_FAILED");
		}
		assertProblem(send(mcp(this.token, MEAL).header("Origin", "https://" + NAME + ".example.com")), 403, "FORBIDDEN");
		assertProblem(send(mcp(NAME, MEAL)), 401, "UNAUTHORIZED");
		assertProblem(send(mcp(this.token, MEAL).setHeader("Content-Type", "text/" + NAME)), 415, "REQUEST_NOT_SUPPORTED");
		assertProblem(send(mcp(this.token, MEAL).setHeader("Accept", "text/" + NAME)), 406, "REQUEST_NOT_SUPPORTED");
		assertProblem(send(mcp(this.token, MEAL).PUT(BodyPublishers.ofString(MEAL))), 405,
				"REQUEST_NOT_SUPPORTED");

		assertThat(count("meal_log")).isZero();
		assertNoData(output);
	}

	private void assertNoData(CapturedOutput output) {
		assertThat(output.getAll()).doesNotContainIgnoringCase(NAME)
			.doesNotContainIgnoringCase(DESCRIPTION)
			.doesNotContainIgnoringCase(KEY)
			.doesNotContain("735.19", "8462", "8463", "sammich_", this.token);
	}

}
