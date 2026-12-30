package sammich.mcp;

import java.util.UUID;

import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import sammich.auth.Credential;
import sammich.common.JsonFields;

import static org.assertj.core.api.Assertions.assertThat;

/** Every error code a tool can return. {@link ToolInputTests} covers VALIDATION_FAILED in detail. */
@ExtendWith(OutputCaptureExtension.class)
@Import(ToolErrorTests.FailingTools.class)
class ToolErrorTests extends McpTests {

	private static final String SECRET = "Zanzibarkeks";

	private static final String INTERNAL_ERROR = """
			{"code":"INTERNAL_ERROR","message":"An unexpected error occurred."}""";

	private static final String BANANA = """
			{"idempotencyKey": "example-key-1", "items": [{"estimate": \
			{"description": "Banana", "kcal": 105, "protein": 1.3, "carbs": 27, "fat": 0.4}}]}""";

	@Test
	void validationFailed() {
		assertThat(text(call("delete_entry", "{\"entryId\": 5}"))).isEqualTo("""
				{"code":"VALIDATION_FAILED","message":"The request is not valid.",\
				"errors":[{"field":"entryId","message":"must be a UUID"}]}""");
	}

	@Test
	void rulesThatNeedStoredDataAreValidationErrorsToo() {
		UUID product = createProduct("Apfelsaft", "ML", "46", "0.1", "11", "0.1", null);

		assertThat(errorsOf("log_meal",
				"{\"items\": [{\"productId\": \"" + product + "\", \"amount\": 1, \"unit\": \"SERVING\"}]}"))
			.containsExactly("items[0].unit: must be BASE, because the product has no serving size");
	}

	@Test
	void notFound() {
		assertThat(assertError("delete_entry", "{\"entryId\": \"" + UNKNOWN_ID + "\"}", "NOT_FOUND").path("message")
			.asString()).isEqualTo("Entry not found.");
		assertError("update_entry", "{\"entryId\": \"" + UNKNOWN_ID + "\", \"amount\": 5}", "NOT_FOUND");
		assertThat(assertError("save_product", """
				{"productId": "%s", "name": "A", "basis": "G", "kcal": 13, "protein": 1, "carbs": 0, "fat": 1}"""
			.formatted(UNKNOWN_ID), "NOT_FOUND").path("message").asString()).isEqualTo("Product not found.");
	}

	@Test
	void idempotencyConflict() {
		callText("log_meal", BANANA);

		assertThat(text(call("log_meal", BANANA.replace("105", "106")))).isEqualTo("""
				{"code":"IDEMPOTENCY_CONFLICT",\
				"message":"This idempotency key was already used for a different meal."}""");
		assertError("log_meal", BANANA.replace("105", "106"), "IDEMPOTENCY_CONFLICT");
		assertThat(count("meal_log")).isEqualTo(1);
	}

	@Test
	void unexpectedExceptionsAreReportedWithoutTheirText(CapturedOutput output) {
		for (String tool : new String[] { "fail_exception", "fail_error" }) {
			assertThat(text(call(tool, "{}"))).isEqualTo(INTERNAL_ERROR);
			assertError(tool, "{}", "INTERNAL_ERROR");
		}

		assertThat(output).contains("Unexpected error: java.lang.IllegalStateException",
				"Caused by: java.lang.IllegalArgumentException", "Unexpected error: java.lang.AssertionError",
				"FailingTools")
			.doesNotContain(SECRET);
	}

	@Test
	void databaseErrorsAreReportedWithoutTheirText(CapturedOutput output) {
		this.jdbcTemplate.execute("ALTER TABLE meal_entry ADD CONSTRAINT test_failure CHECK (name = 'x')");
		try {
			assertThat(text(call("log_meal", BANANA))).isEqualTo(INTERNAL_ERROR);
		}
		finally {
			this.jdbcTemplate.execute("ALTER TABLE meal_entry DROP CONSTRAINT test_failure");
		}

		assertThat(count("meal_log")).isZero();
		assertThat(output).contains("(SQL state 23514)").doesNotContain("Banana", "test_failure");
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class FailingTools {

		@Bean
		McpTool exceptionTool() {
			return tool("fail_exception", () -> {
				throw new IllegalStateException(SECRET, new IllegalArgumentException(SECRET));
			});
		}

		@Bean
		McpTool errorTool() {
			return tool("fail_error", () -> {
				throw new AssertionError(SECRET);
			});
		}

		private static McpTool tool(String name, Runnable action) {
			return new McpTool() {
				@Override
				public Tool definition() {
					return InputSchema.object().tool(name, name, name, Hints.READ_ONLY);
				}

				@Override
				public Object call(JsonFields input, Credential credential) {
					action.run();
					return null;
				}
			};
		}

	}

}
