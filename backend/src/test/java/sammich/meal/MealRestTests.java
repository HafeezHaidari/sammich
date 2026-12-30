package sammich.meal;

import java.math.BigDecimal;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.Collections;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;

import sammich.RestTests;
import sammich.TestClock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeout;

@Import(TestClock.Configuration.class)
class MealRestTests extends RestTests {

	private static final String MEALS = "/api/v1/meals";

	private static final String KEY = "example-key-1";

	private static final String UNKNOWN = "00000000-0000-0000-0000-000000000099";

	private static final String BANANA = estimate("Banana", "105", "1.3", "27", "0.4");

	@Autowired
	private TestClock clock;

	@Autowired
	private MealService service;

	@BeforeEach
	void setClock() {
		this.clock.set("2026-12-29T07:15:00Z");
	}

	// Documented JSON and stored values

	/** The example from the architecture document. */
	@Test
	void logsDocumentedMeal() {
		UUID skyr = createSkyr();

		HttpResponse<String> response = post(MEALS, """
				{
				  "idempotencyKey": "5f0c2f0e-breakfast",
				  "eatenAt": null,
				  "items": [
				    {"productId": "%s", "amount": 250, "unit": "BASE"},
				    {"estimate": {"description": "Banana", "kcal": 105, "protein": 1.3, "carbs": 27, "fat": 0.4}}
				  ]
				}""".formatted(skyr));

		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
		JsonNode meal = json(response);
		String day = """
				{"date":"2026-12-29","timezone":"Europe/Berlin","updatedAt":"2026-12-29T07:15:00Z",\
				"kcal":{"consumed":263,"target":null,"remaining":null,"percent":null},\
				"protein":{"consumed":28.8,"target":null,"remaining":null,"percent":null},\
				"carbs":{"consumed":37,"target":null,"remaining":null,"percent":null},\
				"fat":{"consumed":0.9,"target":null,"remaining":null,"percent":null},\
				"targetsSet":false,"entryCount":2,"estimatedCount":1""";
		String entries = """
				"entries":[{"id":"%s","productId":"%s","name":"Skyr Natur (Example Dairy)","estimated":false,\
				"amount":250,"basis":"G","kcal":158,"protein":27.5,"carbs":10,"fat":0.5,\
				"eatenAt":"2026-12-29T07:15:00Z"},\
				{"id":"%s","productId":null,"name":"Banana","estimated":true,"amount":null,"basis":null,\
				"kcal":105,"protein":1.3,"carbs":27,"fat":0.4,"eatenAt":"2026-12-29T07:15:00Z"}]"""
			.formatted(entryId(meal, 0), skyr, entryId(meal, 1));
		assertThat(response.body()).isEqualTo("{\"mealLogId\":\"" + mealLogId(meal)
				+ "\",\"replayed\":false,\"possibleDuplicateOf\":null," + entries + ",\"day\":" + day + "}}");
		assertThat(get("/api/v1/days/2026-12-29").body()).isEqualTo(day + "," + entries + "}");

		assertThat(storedEntry(entryId(meal, 0))).isEqualTo(
				"250.00 G | 63.00 11.00 4.00 0.20 | 157.50 27.50 10.00 0.50 | 2026-12-29 | " + mealLogId(meal));
		assertThat(storedEntry(entryId(meal, 1)))
			.isEqualTo("105.00 1.30 27.00 0.40 | 2026-12-29 | " + mealLogId(meal));
		Map<String, Object> log = this.jdbcTemplate.queryForMap("SELECT * FROM meal_log");
		assertThat(log).containsEntry("idempotency_key", "5f0c2f0e-breakfast").containsEntry("access_token_id", null);
	}

	@Test
	void roundsTotalsHalfUp() {
		UUID product = createProduct("Rounding", "G", "0.5", "0.49", "1.5", "0", null);

		JsonNode meal = logged(KEY, item(product, "1", null));

		// 0.005, 0.0049 and 0.015 before rounding
		assertThat(storedEntry(entryId(meal, 0))).contains("| 0.01 0.00 0.02 0.00 |");
	}

	@Test
	void copiesNameWithoutBrand() {
		HttpResponse<String> product = post("/api/v1/products",
				"{\"name\": \"Plain\", \"basis\": \"G\", \"kcal\": 0, \"protein\": 0, \"carbs\": 0, \"fat\": 0}");
		String id = json(product).path("product").path("id").asString();

		assertThat(logged(KEY, item(id, "1", null)).path("entries").get(0).path("name").asString()).isEqualTo("Plain");
	}

	@ParameterizedTest
	@CsvSource({ "1, 150.00, 94.50", "0.5, 75.00, 47.25", "2.5, 375.00, 236.25", "0.333, 49.95, 31.47",
			"0.3333333333, 50.00, 31.50" })
	void convertsServings(String servings, String amount, String kcal) {
		JsonNode meal = logged(KEY, item(createSkyr(), servings, "SERVING"));

		assertThat(storedEntry(entryId(meal, 0))).startsWith(amount + " G |").contains("| " + kcal + " ");
	}

	@Test
	void limitsServingsTo20Decimals() {
		UUID skyr = createSkyr();

		JsonNode meal = logged(KEY, item(skyr, "0.33333333333333333333", "SERVING"));

		assertThat(storedEntry(entryId(meal, 0))).startsWith("50.00 G |").contains("| 31.50 ");
		assertInvalid(log("example-key-2", item(skyr, "0.333333333333333333333", "SERVING")), "items[0].amount");
		assertTimeout(Duration.ofSeconds(2), () -> {
			for (String amount : List.of("1e1000000000", "1e-1000000000")) {
				assertInvalid(log("example-key-2", item(skyr, amount, "SERVING")), "items[0].amount");
			}
		});
	}

	@Test
	void logsDrinkInMl() {
		UUID drink = createProduct("Oat Drink", "ML", "45", "1", "6.5", "1.5", "200");

		JsonNode meal = logged(KEY, item(drink, "330", null), item(drink, "1", "SERVING"));

		assertThat(storedEntry(entryId(meal, 0))).startsWith("330.00 ML |").contains("| 148.50 3.30 21.45 4.95 |");
		assertThat(storedEntry(entryId(meal, 1))).startsWith("200.00 ML |").contains("| 90.00 2.00 13.00 3.00 |");
		assertThat(meal.path("entries").get(0).path("basis").asString()).isEqualTo("ML");
	}

	@Test
	void rejectsServingWithoutServingSize() {
		UUID product = createProduct("Loose", "G", "10", "1", "1", "0", null);

		assertInvalid(log(KEY, item(product, "1", "SERVING")), "items[0].unit");
	}

	@Test
	void laterChangeOfProductDoesNotChangeEntries() {
		UUID skyr = createSkyr();
		JsonNode meal = logged(KEY, item(skyr, "250", null));
		String day = get("/api/v1/days/2026-12-29").body();
		String stored = storedEntry(entryId(meal, 0));

		assertThat(put("/api/v1/products/" + skyr, """
				{"name": "Renamed", "basis": "ML", "kcal": 100, "protein": 20, "carbs": 3, "fat": 1}""").statusCode())
			.isEqualTo(200);

		assertThat(get("/api/v1/days/2026-12-29").body()).isEqualTo(day);
		assertThat(storedEntry(entryId(meal, 0))).isEqualTo(stored);
		JsonNode replay = replayed(KEY, item(skyr, "250", null));
		assertThat(replay.path("entries")).isEqualTo(meal.path("entries"));
		assertThat(replay.path("day")).isEqualTo(meal.path("day"));
		JsonNode changed = logged("example-key-2", item(skyr, "250", null)).path("entries").get(0);
		assertThat(changed.path("name").asString()).isEqualTo("Renamed");
		assertThat(changed.path("basis").asString()).isEqualTo("ML");
		assertThat(changed.path("kcal").intValue()).isEqualTo(250);
	}

	/** Random IDs would show another order in almost every run. */
	@Test
	void keepsOrderOfItems() {
		String[] items = IntStream.range(0, 30).mapToObj((i) -> estimate("Item " + i, "1", "1", "1", "1")).toArray(String[]::new);
		List<String> expected = IntStream.range(0, 30).mapToObj((i) -> "Item " + i).toList();

		assertThat(names(logged(KEY, items))).isEqualTo(expected);
		assertThat(names(json(get("/api/v1/days/2026-12-29")))).isEqualTo(expected);
		assertThat(names(replayed(KEY, items))).isEqualTo(expected);
	}

	/** The MCP tool will use the service without a key. */
	@Test
	void serviceLogsWithoutKeyEveryTime() {
		MealInput input = new MealInput(null, null, List.of(new ItemInput(null, null, null, new EstimateInput("Banana",
				new BigDecimal("105"), new BigDecimal("1.3"), new BigDecimal("27"), new BigDecimal("0.4")))));

		assertThat(this.service.validate(input)).isEmpty();
		LogResult.Logged first = (LogResult.Logged) this.service.log(input);
		LogResult.Logged second = (LogResult.Logged) this.service.log(input);

		assertThat(first.replayed()).isFalse();
		assertThat(second.replayed()).isFalse();
		assertThat(second.possibleDuplicateOf()).isEqualTo(first.mealLogId());
		assertThat(count("meal_entry")).isEqualTo(2);
	}

	// Limits

	@ParameterizedTest
	@CsvSource({ "0.005, 0.01", "0.01, 0.01", "10000, 10000.00", "10000.004, 10000.00", "1.005, 1.01" })
	void acceptsAmount(String amount, String stored) {
		assertThat(storedEntry(entryId(logged(KEY, item(createSkyr(), amount, null)), 0))).startsWith(stored + " G |");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "0.004", "-1", "10000.005", "10000.01", "1e1000000000", "1e-1000000000", "\"250\"",
			"null" })
	void rejectsAmount(String amount) {
		assertInvalid(log(KEY, item(createSkyr(), amount, null)), "items[0].amount");
		assertInvalid(log(KEY, item(createSkyr(), amount, "BASE")), "items[0].amount");
		assertThat(count("meal_log")).isZero();
	}

	/** One serving has 150 g, so 66.66 servings have 9,999 g and 66.67 have 10,000.50 g. */
	@Test
	void limitsServingsAfterConversion() {
		UUID skyr = createSkyr();
		UUID crumb = createProduct("Crumb", "G", "10", "1", "1", "0", "0.1");

		assertThat(storedEntry(entryId(logged(KEY, item(skyr, "66.66", "SERVING")), 0))).startsWith("9999.00 G |");
		assertInvalid(log("example-key-2", item(skyr, "66.67", "SERVING")), "items[0].amount");
		// Only the resulting 0.6 g count, not that 0.004 would be rounded to 0.
		assertThat(storedEntry(entryId(logged("example-key-4", item(skyr, "0.004", "SERVING")), 0)))
			.startsWith("0.60 G |");
		assertInvalid(log("example-key-2", item(skyr, "1e1000000000", "SERVING")), "items[0].amount");
		assertInvalid(log("example-key-2", item(crumb, "0.04", "SERVING")), "items[0].amount");
		assertThat(storedEntry(entryId(logged("example-key-2", item(crumb, "0.05", "SERVING")), 0)))
			.startsWith("0.01 G |");
		// More than 10,000 servings are fine if the result is not.
		assertThat(storedEntry(entryId(logged("example-key-3", item(crumb, "100000", "SERVING")), 0)))
			.startsWith("10000.00 G |");
	}

	@Test
	void limitsNumberOfItems() {
		assertInvalid(log(KEY), "items");
		assertInvalid(log(KEY, Collections.nCopies(31, BANANA).toArray(String[]::new)), "items");
		assertThat(logged(KEY, BANANA).path("entries").size()).isEqualTo(1);
		assertThat(logged("example-key-2", Collections.nCopies(30, BANANA).toArray(String[]::new)).path("entries").size())
			.isEqualTo(30);
	}

	@Test
	void limitsDescription() {
		assertInvalid(log(KEY, estimate("", "1", "1", "1", "1")), "items[0].estimate.description");
		assertInvalid(log(KEY, estimate(" \u00a0", "1", "1", "1", "1")), "items[0].estimate.description");
		assertInvalid(log(KEY, estimate("x".repeat(201), "1", "1", "1", "1")), "items[0].estimate.description");
		assertInvalid(log(KEY, estimate("a\\u0000b", "1", "1", "1", "1")), "items[0].estimate.description");
		assertThat(names(logged(KEY, estimate("x", "1", "1", "1", "1")))).containsExactly("x");
		// An emoji is one character.
		assertThat(names(logged("example-key-2", estimate(" " + "🍌".repeat(200) + " ", "1", "1", "1", "1"))))
			.containsExactly("🍌".repeat(200));
	}

	@ParameterizedTest
	@CsvSource({ "0, 0, 0.00 0.00 0.00 0.00", "-0.004, -0.004, 0.00 0.00 0.00 0.00",
			"10000, 1000, 10000.00 1000.00 1000.00 1000.00", "10000.004, 1000.004, 10000.00 1000.00 1000.00 1000.00",
			"1.005, 1.005, 1.01 1.01 1.01 1.01" })
	void acceptsValuesOfEstimate(String kcal, String macro, String stored) {
		assertThat(storedEntry(entryId(logged(KEY, estimate("Example", kcal, macro, macro, macro)), 0)))
			.startsWith(stored + " |");
	}

	@ParameterizedTest
	@CsvSource({ "-0.005, -0.005", "10000.005, 1000.005", "10000.01, 1000.01", "1e1000000000, 1e1000000000",
			"null, null", "'\"1\"', '\"1\"'" })
	void rejectsValuesOfEstimate(String kcal, String macro) {
		assertInvalid(log(KEY, estimate("Example", kcal, macro, macro, macro)), "items[0].estimate.kcal",
				"items[0].estimate.protein", "items[0].estimate.carbs", "items[0].estimate.fat");
	}

	@Test
	void limitsKey() {
		assertInvalid(log("1234567", BANANA), "idempotencyKey");
		assertInvalid(log("k".repeat(101), BANANA), "idempotencyKey");
		assertInvalid(log("12345678\\u0000", BANANA), "idempotencyKey");
		assertInvalid(post(MEALS, "{\"items\": [" + BANANA + "]}"), "idempotencyKey");
		assertInvalid(post(MEALS, "{\"idempotencyKey\": null, \"items\": [" + BANANA + "]}"), "idempotencyKey");
		assertInvalid(post(MEALS, "{\"idempotencyKey\": 12345678, \"items\": [" + BANANA + "]}"), "idempotencyKey");
		logged("12345678", BANANA);
		logged("k".repeat(100), BANANA);
	}

	/** Neither spaces nor upper and lower case are ignored. */
	@Test
	void comparesKeyExactly() {
		logged("example-key", BANANA);
		logged("Example-key", BANANA);
		logged("example-key ", BANANA);
	}

	// Structure and errors

	@Test
	void requiresProductOrEstimate() {
		UUID skyr = createSkyr();
		String estimate = BANANA.substring(1);

		assertInvalid(log(KEY, "{}"), "items[0].productId", "items[0].amount");
		assertInvalid(log(KEY, "{\"productId\": \"" + skyr + "\", \"amount\": 1, " + estimate), "items[0]");
		assertInvalid(log(KEY, "{\"amount\": 1, " + estimate), "items[0].amount");
		assertInvalid(log(KEY, "{\"unit\": \"BASE\", " + estimate), "items[0].unit");
		assertInvalid(log(KEY, "{\"estimate\": {}}"), "items[0].estimate.description", "items[0].estimate.kcal",
				"items[0].estimate.protein", "items[0].estimate.carbs", "items[0].estimate.fat");
		// Null is the same as missing.
		logged(KEY, "{\"productId\": null, \"amount\": null, \"unit\": null, " + estimate);
		logged("example-key-2", "{\"productId\": \"" + skyr + "\", \"amount\": 1, \"unit\": null, \"estimate\": null}");
	}

	/** Each wrong type leads to exactly one error, not to further ones about missing values. */
	@Test
	void reportsWrongTypesOnce() {
		assertInvalid(post(MEALS, "{\"idempotencyKey\": \"" + KEY + "\"}"), "items");
		for (String items : List.of("null", "{}", "\"text\"", "5")) {
			assertInvalid(post(MEALS, "{\"idempotencyKey\": \"" + KEY + "\", \"items\": " + items + "}"), "items");
		}
		for (String item : List.of("null", "[]", "\"text\"", "5")) {
			assertInvalid(log(KEY, BANANA, item), "items[1]");
			if (!item.equals("null")) {
				assertInvalid(log(KEY, BANANA, "{\"estimate\": " + item + "}"), "items[1].estimate");
			}
		}
		for (String id : List.of("5", "\"\"", "\"text\"", "\"1-1-1-1-1\"", "{}")) {
			assertInvalid(log(KEY, "{\"productId\": " + id + ", \"amount\": 1}"), "items[0].productId");
		}
		for (String unit : List.of("\"base\"", "\"G\"", "1")) {
			assertInvalid(log(KEY, "{\"productId\": \"" + UNKNOWN + "\", \"amount\": 1, \"unit\": " + unit + "}"),
					"items[0].unit");
		}
		assertProblem(post(MEALS, "[]"), 400, "VALIDATION_FAILED");
		assertProblem(post(MEALS, "{"), 400, "VALIDATION_FAILED");
	}

	@Test
	void rejectsUnknownFieldsOnEveryLevel() {
		assertInvalid(post(MEALS, """
				{"idempotencyKey": "%s", "note": 1, "items": [
				  {"productId": "%s", "amount": 1, "units": "BASE"},
				  {"estimate": {"description": "Banana", "kcal": 1, "protein": 1, "carbs": 1, "fat": 1, "fiber": 1}}
				]}""".formatted(KEY, UNKNOWN)), "note", "items[0].units", "items[1].estimate.fiber");
	}

	@Test
	void reportsAllErrorsTogether() {
		HttpResponse<String> response = post(MEALS, """
				{"idempotencyKey": "short", "eatenAt": "yesterday", "items": [
				  {"productId": "text", "amount": 0},
				  {"productId": "%s", "amount": 1},
				  {"estimate": {"description": "", "kcal": -1, "protein": 1, "carbs": "1", "fat": 1}, "unit": "BASE"}
				], "extra": true}""".formatted(UNKNOWN));

		assertInvalid(response, "items[0].productId", "items[2].estimate.carbs", "eatenAt", "idempotencyKey",
				"items[0].amount", "items[2].unit", "items[2].estimate.description", "items[2].estimate.kcal", "extra");
	}

	@Test
	void reportsAllErrorsAboutStoredProductsTogetherAndStoresNothing() {
		UUID skyr = createSkyr();
		UUID loose = createProduct("Loose", "G", "10", "1", "1", "0", null);

		assertInvalid(log(KEY, item(skyr, "1", null), item(UNKNOWN, "1", null), BANANA, item(loose, "1", "SERVING"),
				item(skyr, "1000", "SERVING"), item(UNKNOWN, "1", null)), "items[1].productId", "items[3].unit",
				"items[4].amount", "items[5].productId");
		assertThat(count("meal_log")).isZero();
		assertThat(count("meal_entry")).isZero();
		// The key is still free.
		logged(KEY, BANANA);
	}

	@Test
	void oneInvalidItemStoresNothing() {
		assertInvalid(log(KEY, BANANA, BANANA, estimate("Example", "-1", "1", "1", "1")), "items[2].estimate.kcal");
		assertThat(count("meal_log")).isZero();
		assertThat(count("meal_entry")).isZero();
	}

	@Test
	void acceptsOnlyJson() {
		String body = body(KEY, null, BANANA);

		assertProblem(get(MEALS), 405, "REQUEST_NOT_SUPPORTED");
		assertProblem(send(request(MEALS).header("Content-Type", "text/plain").POST(BodyPublishers.ofString(body))), 415,
				"REQUEST_NOT_SUPPORTED");
		assertProblem(send(request(MEALS).header("Content-Type", "application/json")
			.header("Accept", "text/plain")
			.POST(BodyPublishers.ofString(body))), 406, "REQUEST_NOT_SUPPORTED");
		assertThat(count("meal_log")).isZero();
	}

	// eatenAt

	@ParameterizedTest
	@CsvSource({
			// with offset
			"2026-12-29T07:15:00Z, 2026-12-29T07:15:00Z, 2026-12-29",
			"2026-12-29T07:15:00+01:00, 2026-12-29T06:15:00Z, 2026-12-29",
			"2026-12-28T20:00:00-05:00, 2026-12-29T01:00:00Z, 2026-12-29",
			// without offset in winter and summer, also without seconds
			"2026-12-29T07:15:00, 2026-12-29T06:15:00Z, 2026-12-29", "2026-07-15T07:15, 2026-07-15T05:15:00Z, 2026-07-15",
			// around and in the skipped hour
			"2026-03-29T01:59:59, 2026-03-29T00:59:59Z, 2026-03-29",
			"2026-03-29T02:00:00, 2026-03-29T01:00:00Z, 2026-03-29",
			"2026-03-29T02:30:00, 2026-03-29T01:30:00Z, 2026-03-29",
			"2026-03-29T03:00:00, 2026-03-29T01:00:00Z, 2026-03-29",
			// around and in the repeated hour, where an offset can name the second one
			"2026-10-25T02:00:00, 2026-10-25T00:00:00Z, 2026-10-25",
			"2026-10-25T02:30:00, 2026-10-25T00:30:00Z, 2026-10-25",
			"2026-10-25T02:30:00+01:00, 2026-10-25T01:30:00Z, 2026-10-25",
			"2026-10-25T03:00:00, 2026-10-25T02:00:00Z, 2026-10-25",
			// around midnight in Berlin
			"2026-12-28T23:59:59, 2026-12-28T22:59:59Z, 2026-12-28", "2026-12-29T00:00:00, 2026-12-28T23:00:00Z, 2026-12-29",
			"2026-07-15T21:59:59Z, 2026-07-15T21:59:59Z, 2026-07-15", "2026-07-15T22:00:00Z, 2026-07-15T22:00:00Z, 2026-07-16",
			// more digits than PostgreSQL stores must not move the entry into the next day
			"2026-12-28T23:59:59.999999999, 2026-12-28T22:59:59.999999Z, 2026-12-28",
			// limits: exactly 24 hours ahead, and the first day
			"2026-12-30T07:15:00Z, 2026-12-30T07:15:00Z, 2026-12-30", "2000-01-01T00:00:00, 1999-12-31T23:00:00Z, 2000-01-01" })
	void readsEatenAt(String eatenAt, String instant, String day) {
		HttpResponse<String> response = post(MEALS, body(KEY, eatenAt, BANANA));

		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		JsonNode meal = json(response);
		assertThat(meal.path("entries").get(0).path("eatenAt").asString()).isEqualTo(instant);
		assertThat(meal.path("day").path("date").asString()).isEqualTo(day);
		assertThat(meal.path("day").path("entryCount").intValue()).isEqualTo(1);
		assertThat(storedEntry(entryId(meal, 0))).contains("| " + day + " |");
	}

	@ParameterizedTest
	@ValueSource(strings = { "2026-12-30T07:15:01Z", "2026-12-30T08:15:01", "1999-12-31T22:59:59Z", "1999-12-31T23:59:59",
			"-999999999-01-01T00:00:00", "+999999999-12-31T23:59:59", "", "2026-12-29", "07:15", "2026-12-29 07:15:00",
			"2026-02-30T07:15:00", "2026-12-29T24:00:00", "2026-12-29T07:15:00[Europe/Berlin]", " 2026-12-29T07:15:00",
			"1798528500" })
	void rejectsEatenAt(String eatenAt) {
		assertInvalid(post(MEALS, body(KEY, eatenAt, BANANA)), "eatenAt");
	}

	@ParameterizedTest
	@CsvSource({ "2026-12-28T22:59:59.999999999Z, 2026-12-28T22:59:59.999999Z, 2026-12-28",
			"2026-12-28T23:00:00Z, 2026-12-28T23:00:00Z, 2026-12-29" })
	void usesCurrentTimeWithoutEatenAt(String now, String instant, String day) {
		this.clock.set(now);

		JsonNode meal = logged(KEY, BANANA);

		assertThat(meal.path("entries").get(0).path("eatenAt").asString()).isEqualTo(instant);
		assertThat(meal.path("day").path("date").asString()).isEqualTo(day);
	}

	// Replays

	@Test
	void replaysSameContent() {
		UUID skyr = createSkyr();
		JsonNode meal = logged(KEY, item(skyr, "250", null), BANANA);
		this.clock.set("2026-12-29T09:00:00Z");

		HttpResponse<String> response = log(KEY, item(skyr, "250.0", "BASE"),
				estimate("Banana", "105.00", "1.30", "2.7e1", "0.40"));

		assertThat(response.statusCode()).isEqualTo(200);
		JsonNode replay = json(response);
		assertThat(replay.path("replayed").booleanValue()).isTrue();
		assertThat(mealLogId(replay)).isEqualTo(mealLogId(meal));
		assertThat(replay.path("entries")).isEqualTo(meal.path("entries"));
		assertThat(replay.path("day").path("entryCount").intValue()).isEqualTo(2);
		assertThat(count("meal_log")).isEqualTo(1);
		assertThat(count("meal_entry")).isEqualTo(2);
	}

	@Test
	void rejectsSameKeyWithDifferentContent() {
		UUID skyr = createSkyr();
		String item = item(skyr, "250", null);
		logged(KEY, item, BANANA);

		for (HttpResponse<String> response : List.of(log(KEY, item), log(KEY, BANANA, item),
				log(KEY, item(skyr, "251", null), BANANA), log(KEY, item(skyr, "250", "SERVING"), BANANA),
				log(KEY, item, estimate("Apple", "105", "1.3", "27", "0.4")),
				// The key is checked before the products.
				log(KEY, item(UNKNOWN, "250", null), BANANA),
				// The time of the first call, but this time given.
				post(MEALS, body(KEY, "2026-12-29T07:15:00Z", item, BANANA)))) {
			assertProblem(response, 409, "IDEMPOTENCY_CONFLICT");
		}
		// The input is checked before the key.
		assertInvalid(log(KEY, item(skyr, "0", null)), "items[0].amount");
		assertThat(count("meal_log")).isEqualTo(1);
		assertThat(count("meal_entry")).isEqualTo(2);
	}

	@Test
	void comparesEatenAtAsInstant() {
		JsonNode meal = json(post(MEALS, body(KEY, "2026-12-28T20:00:00", BANANA)));

		HttpResponse<String> replay = post(MEALS, body(KEY, "2026-12-28T19:00:00Z", BANANA));

		assertThat(replay.statusCode()).isEqualTo(200);
		assertThat(mealLogId(json(replay))).isEqualTo(mealLogId(meal));
		assertProblem(post(MEALS, body(KEY, "2026-12-28T20:00:01", BANANA)), 409, "IDEMPOTENCY_CONFLICT");
		assertProblem(log(KEY, BANANA), 409, "IDEMPOTENCY_CONFLICT");
	}

	@Test
	void replayReturnsRemainingEntriesAndDoesNotRecreateDeletedOnes() {
		String apple = estimate("Apple", "50", "0", "12", "0");
		JsonNode meal = logged(KEY, BANANA, apple);

		deleteEntry(entryId(meal, 0));
		assertThat(names(replayed(KEY, BANANA, apple))).containsExactly("Apple");

		deleteEntry(entryId(meal, 1));
		JsonNode replay = replayed(KEY, BANANA, apple);
		assertThat(mealLogId(replay)).isEqualTo(mealLogId(meal));
		assertThat(replay.path("entries").size()).isZero();
		assertThat(replay.path("day").path("entryCount").intValue()).isZero();
		assertThat(count("meal_entry")).isZero();
	}

	/** Also when the replay comes on another day, or an entry was moved to one. */
	@Test
	void replayReturnsDayTheMealWasLoggedTo() {
		JsonNode meal = logged(KEY, BANANA);
		post(MEALS, body("example-key-2", "2026-12-20T12:00:00", BANANA));
		this.jdbcTemplate.update(
				"UPDATE meal_entry SET eaten_at = '2026-12-10T12:00:00Z', local_date = '2026-12-10' WHERE id = ?",
				UUID.fromString(entryId(meal, 0)));
		this.clock.set("2026-12-31T12:00:00Z");

		JsonNode moved = replayed(KEY, BANANA);
		assertThat(moved.path("day").path("date").asString()).isEqualTo("2026-12-29");
		assertThat(moved.path("entries").get(0).path("eatenAt").asString()).isEqualTo("2026-12-10T12:00:00Z");
		assertThat(json(post(MEALS, body("example-key-2", "2026-12-20T12:00:00", BANANA))).path("day").path("date").asString())
			.isEqualTo("2026-12-20");
	}

	// Possible duplicates

	@ParameterizedTest
	@CsvSource({ "2026-12-29T07:24:59Z, true", "2026-12-29T07:25:00Z, true", "2026-12-29T07:25:01Z, false" })
	void flagsSameContentWithinTenMinutes(String now, boolean flagged) {
		JsonNode first = logged(KEY, BANANA);
		this.clock.set(now);

		JsonNode second = logged("example-key-2", BANANA);

		JsonNode duplicate = second.path("possibleDuplicateOf");
		if (flagged) {
			assertThat(duplicate.asString()).isEqualTo(mealLogId(first));
		}
		else {
			assertThat(duplicate.isNull()).isTrue();
		}
		assertThat(count("meal_entry")).isEqualTo(2);
		assertThat(replayed("example-key-2", BANANA).path("possibleDuplicateOf").isNull()).isTrue();
	}

	@Test
	void flagsNewestMealThatStillHasEntries() {
		logged("example-key-1", BANANA);
		this.clock.set("2026-12-29T07:16:00Z");
		JsonNode second = logged("example-key-2", BANANA, BANANA);
		this.clock.set("2026-12-29T07:17:00Z");
		JsonNode third = logged("example-key-3", BANANA, BANANA);
		this.clock.set("2026-12-29T07:18:00Z");
		JsonNode fourth = logged("example-key-4", BANANA, BANANA);
		assertThat(fourth.path("possibleDuplicateOf").asString()).isEqualTo(mealLogId(third));

		// One of two entries is left, so the meal still counts.
		deleteEntry(entryId(fourth, 0));
		assertThat(logged("example-key-5", BANANA, BANANA).path("possibleDuplicateOf").asString())
			.isEqualTo(mealLogId(fourth));

		deleteMealEntries(mealLogId(fourth));
		deleteMealEntries(mealLogId(third));
		this.jdbcTemplate.update("""
				DELETE FROM meal_entry
				WHERE meal_log_id = (SELECT id FROM meal_log WHERE idempotency_key = 'example-key-5')""");
		assertThat(logged("example-key-6", BANANA, BANANA).path("possibleDuplicateOf").asString())
			.isEqualTo(mealLogId(second));
	}

	@Test
	void doesNotFlagDeletedOrDifferentMeal() {
		JsonNode first = logged(KEY, BANANA);
		assertThat(logged("example-key-2", BANANA, BANANA).path("possibleDuplicateOf").isNull()).isTrue();

		deleteMealEntries(mealLogId(first));

		assertThat(logged("example-key-3", BANANA).path("possibleDuplicateOf").isNull()).isTrue();
	}

	// Helpers

	private UUID createSkyr() {
		// Name and brand are unique, so only the first one gets the documented name.
		String name = (count("product") == 0) ? "Skyr Natur" : "Skyr " + UUID.randomUUID();
		return createProduct(name, "G", "63", "11", "4", "0.2", "150");
	}

	private HttpResponse<String> log(String key, String... items) {
		return post(MEALS, body(key, null, items));
	}

	private JsonNode logged(String key, String... items) {
		HttpResponse<String> response = log(key, items);
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		assertThat(json(response).path("replayed").booleanValue()).isFalse();
		return json(response);
	}

	private JsonNode replayed(String key, String... items) {
		HttpResponse<String> response = log(key, items);
		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		assertThat(json(response).path("replayed").booleanValue()).isTrue();
		return json(response);
	}

	private static String body(String key, String eatenAt, String... items) {
		return "{\"idempotencyKey\": \"" + key + "\", "
				+ ((eatenAt != null) ? "\"eatenAt\": \"" + eatenAt + "\", " : "") + "\"items\": ["
				+ String.join(", ", items) + "]}";
	}

	private static String item(Object productId, String amount, String unit) {
		return "{\"productId\": \"" + productId + "\", \"amount\": " + amount
				+ ((unit != null) ? ", \"unit\": \"" + unit + "\"" : "") + "}";
	}

	private static String estimate(String description, String kcal, String protein, String carbs, String fat) {
		return """
				{"estimate": {"description": "%s", "kcal": %s, "protein": %s, "carbs": %s, "fat": %s}}"""
			.formatted(description, kcal, protein, carbs, fat);
	}

	private void assertInvalid(HttpResponse<String> response, String... fields) {
		JsonNode problem = assertProblem(response, 400, "VALIDATION_FAILED");
		assertThat(problem.path("errors").values()).extracting((error) -> error.path("field").asString())
			.containsExactly(fields);
	}

	private static String mealLogId(JsonNode meal) {
		return meal.path("mealLogId").asString();
	}

	private static String entryId(JsonNode meal, int index) {
		return meal.path("entries").get(index).path("id").asString();
	}

	private static List<String> names(JsonNode node) {
		return node.path("entries").values().stream().map((entry) -> entry.path("name").asString()).toList();
	}

	/** Amount and basis, values per 100, totals, day and log call. Missing values are left out. */
	private String storedEntry(String id) {
		return this.jdbcTemplate.queryForObject("""
				SELECT concat_ws(' | ', nullif(concat_ws(' ', amount, basis), ''),
				    nullif(concat_ws(' ', kcal_per_100, protein_per_100, carbs_per_100, fat_per_100), ''),
				    concat_ws(' ', kcal, protein, carbs, fat), local_date, meal_log_id)
				FROM meal_entry WHERE id = ?::uuid""", String.class, id);
	}

	private void deleteEntry(String id) {
		assertThat(this.jdbcTemplate.update("DELETE FROM meal_entry WHERE id = ?::uuid", id)).isEqualTo(1);
	}

	private void deleteMealEntries(String mealLogId) {
		assertThat(this.jdbcTemplate.update("DELETE FROM meal_entry WHERE meal_log_id = ?::uuid", mealLogId))
			.isPositive();
	}

	private int count(String table) {
		return this.jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
	}

}
