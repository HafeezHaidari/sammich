package sammich.meal;

import java.net.http.HttpRequest.BodyPublishers;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import sammich.RestTests;

import static org.assertj.core.api.Assertions.assertThat;

/** Sends meals that fail in every way. No description, product name, amount or key may reach the log. */
@ExtendWith(OutputCaptureExtension.class)
class MealLogHygieneTests extends RestTests {

	private static final String MEALS = "/api/v1/meals";

	private static final String PRODUCT = "Zanzibarkeks";

	private static final String DESCRIPTION = "Quixotkuchen";

	private static final String KEY = "Xylophonschluessel";

	private static final String AMOUNT = "7351.9";

	private static final String ENERGY = "8462.7";

	@Test
	void failedRequestsLeaveNoMealDataInLog(CapturedOutput output) {
		UUID product = createProduct(PRODUCT, "G", "63", "11", "4", "0.2", null);
		String item = item("\"" + product + "\"", AMOUNT);
		String estimate = estimate(ENERGY);
		String valid = body(item, estimate);

		// The database fails on the first and on the second table.
		for (String table : new String[] { "meal_log", "meal_entry" }) {
			this.jdbcTemplate.execute("ALTER TABLE " + table + " ADD CONSTRAINT test_failure CHECK (created_at IS NULL)");
			try {
				assertProblem(post(MEALS, valid), 500, "INTERNAL_ERROR");
			}
			finally {
				this.jdbcTemplate.execute("ALTER TABLE " + table + " DROP CONSTRAINT test_failure");
			}
		}
		assertThat(post(MEALS, valid).statusCode()).isEqualTo(201);
		assertThat(post(MEALS, valid).statusCode()).isEqualTo(200);
		assertProblem(post(MEALS, body(item)), 409, "IDEMPOTENCY_CONFLICT");

		for (String body : new String[] { body(item("\"" + DESCRIPTION + "\"", AMOUNT)),
				body(item("\"" + product + "\"", "\"" + AMOUNT + "\"")),
				body(item("\"" + product + "\"", AMOUNT + "e1000000000")),
				body(item("\"" + product + "\"", AMOUNT + "e99999999999")), body(item("\"" + product + "\"", DESCRIPTION)),
				body(estimate(ENERGY + "e3")), body(estimate("\"" + DESCRIPTION + "\"")), body("\"" + DESCRIPTION + "\""),
				body(item).replace("\"items\"", "\"eatenAt\": \"" + DESCRIPTION + "\", \"items\""),
				body(item).replace("amount", DESCRIPTION), body(item).replace(KEY, KEY.repeat(10)), "\"" + DESCRIPTION,
				// These two reach the products, so the transaction has to be undone.
				body(item("\"00000000-0000-0000-0000-000000000099\"", AMOUNT)).replace(KEY, KEY + "2"),
				body(item, item.replace("}", ", \"unit\": \"SERVING\"}")).replace(KEY, KEY + "3") }) {
			assertProblem(post(MEALS, body), 400, "VALIDATION_FAILED");
		}
		assertProblem(send(request(MEALS).header("Content-Type", "text/plain").POST(BodyPublishers.ofString(valid))), 415,
				"REQUEST_NOT_SUPPORTED");
		assertProblem(put(MEALS, valid), 405, "REQUEST_NOT_SUPPORTED");

		// Shows that the capture works and that unexpected errors can still be found.
		assertThat(output).contains("Unexpected error", "(SQL state 23514)", "MealLogQueries.insertLog",
				"MealLogQueries.insertEntry");
		assertThat(output.getAll()).doesNotContainIgnoringCase(PRODUCT)
			.doesNotContainIgnoringCase(DESCRIPTION)
			.doesNotContainIgnoringCase(KEY)
			.doesNotContain("7351", "8462");
	}

	private static String body(String... items) {
		return "{\"idempotencyKey\": \"" + KEY + "\", \"items\": [" + String.join(", ", items) + "]}";
	}

	private static String item(String productId, String amount) {
		return "{\"productId\": " + productId + ", \"amount\": " + amount + "}";
	}

	private static String estimate(String kcal) {
		return """
				{"estimate": {"description": "%s", "kcal": %s, "protein": 1, "carbs": 1, "fat": 1}}"""
			.formatted(DESCRIPTION, kcal);
	}

}
