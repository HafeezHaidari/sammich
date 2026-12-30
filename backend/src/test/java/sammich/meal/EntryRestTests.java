package sammich.meal;

import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;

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

/** Every entry is logged at 07:15 UTC on 29 December and edited an hour later. */
@Import(TestClock.Configuration.class)
class EntryRestTests extends RestTests {

	private static final String MEALS = "/api/v1/meals";

	private static final String ENTRIES = "/api/v1/entries/";

	private static final String UNKNOWN = "00000000-0000-0000-0000-000000000099";

	private static final String BANANA = estimate("Banana", "105", "1.3", "27", "0.4");

	@Autowired
	private TestClock clock;

	@BeforeEach
	void setClock() {
		this.clock.set("2026-12-29T07:15:00Z");
	}

	// Documented JSON

	/** The request from the architecture document. */
	@Test
	void editsDocumentedEntry() {
		UUID skyr = createSkyr();
		String id = log(item(skyr, "250"));

		HttpResponse<String> response = edit(id,
				"{\"amount\": 200, \"unit\": \"BASE\", \"eatenAt\": \"2026-12-29T08:30:00\", \"estimate\": null}");

		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
		String entry = """
				{"id":"%s","productId":"%s","name":"Skyr Natur (Example Dairy)","estimated":false,"amount":200,\
				"basis":"G","kcal":126,"protein":22,"carbs":8,"fat":0.4,"eatenAt":"2026-12-29T07:30:00Z"}"""
			.formatted(id, skyr);
		String day = day("2026-12-29", "126", "22", "8", "0.4", 1, 0);
		assertThat(response.body()).isEqualTo("{\"entry\":" + entry + ",\"day\":" + day + "}");
		assertThat(get("/api/v1/days/2026-12-29").body())
			.isEqualTo(day.substring(0, day.length() - 1) + ",\"entries\":[" + entry + "]}");
	}

	@Test
	void deletesEntry() {
		UUID skyr = createSkyr();
		JsonNode entries = logAll(item(skyr, "250"), "{" + BANANA + "}");
		String id = entries.get(0).path("id").asString();
		this.clock.set("2026-12-29T08:15:00Z");

		HttpResponse<String> response = delete(ENTRIES + id);

		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
		assertThat(response.body()).isEqualTo("""
				{"deleted":{"id":"%s","productId":"%s","name":"Skyr Natur (Example Dairy)","estimated":false,\
				"amount":250,"basis":"G","kcal":158,"protein":27.5,"carbs":10,"fat":0.5,\
				"eatenAt":"2026-12-29T07:15:00Z"},"day":%s}"""
			.formatted(id, skyr, day("2026-12-29", "105", "1.3", "27", "0.4", 1, 1)));
		JsonNode day = json(get("/api/v1/days/2026-12-29"));
		assertThat(day.path("entries").size()).isEqualTo(1);
		assertThat(day.path("entries").get(0)).isEqualTo(entries.get(1));
		assertThat(count("meal_log")).isEqualTo(1);

		assertThat(delete(ENTRIES + entries.get(1).path("id").asString()).statusCode()).isEqualTo(200);
		assertThat(count("meal_entry")).isZero();
		assertThat(count("meal_log")).isEqualTo(1);
	}

	@Test
	void unknownAndDeletedEntriesAreNotFound() {
		String id = log("{" + BANANA + "}");
		assertThat(delete(ENTRIES + id).statusCode()).isEqualTo(200);

		for (String missing : List.of(id, UNKNOWN)) {
			assertProblem(delete(ENTRIES + missing), 404, "NOT_FOUND");
			for (String body : List.of("{\"amount\": 1}", "{\"amount\": 1, \"unit\": \"SERVING\"}",
					"{\"eatenAt\": \"2026-12-29T07:15:00Z\"}", "{" + BANANA + "}")) {
				assertProblem(edit(missing, body), 404, "NOT_FOUND");
			}
		}
	}

	// Amount

	@Test
	void recalculatesFromSnapshotAfterProductChanged() {
		UUID skyr = createSkyr();
		String id = log(item(skyr, "250"));
		String snapshot = snapshot(id);
		assertThat(put("/api/v1/products/" + skyr, """
				{"name": "Renamed", "basis": "G", "kcal": 100, "protein": 20, "carbs": 3, "fat": 1, \
				"servingSize": 200}""").statusCode()).isEqualTo(200);

		JsonNode entry = edited(id, "{\"amount\": 100}").path("entry");

		assertThat(entry.path("name").asString()).isEqualTo("Skyr Natur (Example Dairy)");
		assertThat(values(id)).isEqualTo("100.00 | 63.00 11.00 4.00 0.20");
		assertThat(snapshot(id)).isEqualTo(snapshot);

		// The current serving size, but still the old nutrition values.
		edited(id, "{\"amount\": 1, \"unit\": \"SERVING\"}");
		assertThat(values(id)).isEqualTo("200.00 | 126.00 22.00 8.00 0.40");
		assertThat(snapshot(id)).isEqualTo(snapshot);
	}

	@ParameterizedTest
	@CsvSource({ "2, 300.00 | 189.00 33.00 12.00 0.60", "0.3333333333, 50.00 | 31.50 5.50 2.00 0.10",
			"0.004, 0.60 | 0.38 0.07 0.02 0.00" })
	void convertsServings(String servings, String values) {
		String id = log(item(createSkyr(), "250"));

		edited(id, "{\"amount\": " + servings + ", \"unit\": \"SERVING\"}");

		assertThat(values(id)).isEqualTo(values);
	}

	@Test
	void editsDrinkInMl() {
		String id = log(item(createProduct("Oat Drink", "ML", "45", "1", "6.5", "1.5", "200"), "330"));

		assertThat(edited(id, "{\"amount\": 100}").path("entry").path("basis").asString()).isEqualTo("ML");
		assertThat(values(id)).isEqualTo("100.00 | 45.00 1.00 6.50 1.50");
		edited(id, "{\"amount\": 2, \"unit\": \"SERVING\"}");
		assertThat(values(id)).isEqualTo("400.00 | 180.00 4.00 26.00 6.00");
	}

	@Test
	void rejectsServingWithoutServingSize() {
		String id = log(item(createProduct("Loose", "G", "10", "1", "1", "0", null), "50"));

		assertRejected(id, "{\"amount\": 1, \"unit\": \"SERVING\"}", "unit");
		edited(id, "{\"amount\": 60}");
		assertThat(values(id)).isEqualTo("60.00 | 6.00 0.60 0.60 0.00");
	}

	/** A serving of 200 ml must not be calculated with values per 100 g. */
	@Test
	void rejectsServingIfProductChangedBetweenGAndMl() {
		UUID skyr = createSkyr();
		String id = log(item(skyr, "250"));
		assertThat(put("/api/v1/products/" + skyr, """
				{"name": "Skyr Drink", "basis": "ML", "kcal": 60, "protein": 9, "carbs": 5, "fat": 0, \
				"servingSize": 200}""").statusCode()).isEqualTo(200);

		assertRejected(id, "{\"amount\": 1, \"unit\": \"SERVING\"}", "unit");
		assertThat(edited(id, "{\"amount\": 100}").path("entry").path("basis").asString()).isEqualTo("G");
	}

	@ParameterizedTest
	@CsvSource({ "0.005, 0.01", "10000.004, 10000.00", "1.005, 1.01" })
	void acceptsAmount(String amount, String stored) {
		String id = log(item(createSkyr(), "250"));

		edited(id, "{\"amount\": " + amount + "}");

		assertThat(values(id)).startsWith(stored + " |");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "0.004", "-1", "10000.005", "1e1000000000", "1e-1000000000", "\"250\"" })
	void rejectsAmount(String amount) {
		assertRejected(log(item(createSkyr(), "250")), "{\"amount\": " + amount + "}", "amount");
	}

	/** One serving has 150 g. The last value is 0.0045 g. */
	@ParameterizedTest
	@ValueSource(strings = { "0", "-1", "66.67", "1e1000000000", "0.00003" })
	void rejectsServings(String servings) {
		assertRejected(log(item(createSkyr(), "250")), "{\"amount\": " + servings + ", \"unit\": \"SERVING\"}",
				"amount");
	}

	/** Logging has the same limit. */
	@Test
	void loggingRejectsServingsThatRoundToZero() {
		assertInvalid(post(MEALS, """
				{"idempotencyKey": "example-key-2", "items": [\
				{"productId": "%s", "amount": 0.00003, "unit": "SERVING"}]}""".formatted(createSkyr())),
				"items[0].amount");
	}

	// Time

	@Test
	void movesEntryToAnotherDay() {
		UUID skyr = createSkyr();
		String id = logAll(item(skyr, "250"), "{" + BANANA + "}").get(0).path("id").asString();
		String values = values(id);

		JsonNode result = edited(id, "{\"eatenAt\": \"2026-12-27T12:00:00\"}");

		assertThat(result.path("entry").path("eatenAt").asString()).isEqualTo("2026-12-27T11:00:00Z");
		assertThat(result.path("day").path("date").asString()).isEqualTo("2026-12-27");
		assertThat(result.path("day").path("kcal").path("consumed").intValue()).isEqualTo(158);
		assertThat(localDate(id)).isEqualTo("2026-12-27");
		assertThat(values(id)).isEqualTo(values);
		JsonNode oldDay = json(get("/api/v1/days/2026-12-29"));
		assertThat(oldDay.path("entryCount").intValue()).isEqualTo(1);
		assertThat(oldDay.path("kcal").path("consumed").intValue()).isEqualTo(105);
		JsonNode newDay = json(get("/api/v1/days/2026-12-27"));
		assertThat(newDay.path("entries").size()).isEqualTo(1);
		assertThat(newDay.path("entries").get(0)).isEqualTo(result.path("entry"));

		// Deleting returns the day the entry was moved to.
		assertThat(json(delete(ENTRIES + id)).path("day").path("date").asString()).isEqualTo("2026-12-27");
	}

	@ParameterizedTest
	@CsvSource({ "2026-12-27T23:59:59, 2026-12-27T22:59:59Z, 2026-12-27",
			"2026-12-28T00:00:00, 2026-12-27T23:00:00Z, 2026-12-28",
			"2026-12-27T23:00:00Z, 2026-12-27T23:00:00Z, 2026-12-28",
			"2026-12-27T23:59:59.999999999, 2026-12-27T22:59:59.999999Z, 2026-12-27",
			"2026-12-30T08:15:00Z, 2026-12-30T08:15:00Z, 2026-12-30" })
	void readsEatenAt(String eatenAt, String instant, String day) {
		String id = log("{" + BANANA + "}");

		JsonNode result = edited(id, "{\"eatenAt\": \"" + eatenAt + "\"}");

		assertThat(result.path("entry").path("eatenAt").asString()).isEqualTo(instant);
		assertThat(result.path("day").path("date").asString()).isEqualTo(day);
		assertThat(localDate(id)).isEqualTo(day);
		assertThat(values(id)).isEqualTo("105.00 1.30 27.00 0.40");
	}

	@ParameterizedTest
	@ValueSource(strings = { "\"2026-12-30T08:15:01Z\"", "\"1999-12-31T23:59:59\"", "\"2026-12-29\"", "\"\"", "5" })
	void rejectsEatenAt(String eatenAt) {
		assertRejected(log("{" + BANANA + "}"), "{\"eatenAt\": " + eatenAt + "}", "eatenAt");
	}

	// Estimates

	@Test
	void replacesValuesOfEstimate() {
		String id = log("{" + BANANA + "}");

		JsonNode result = edited(id, "{" + estimate(" Large Banana ", "134.5", "1.65", "34.005", "0") + "}");

		JsonNode entry = result.path("entry");
		assertThat(entry.path("name").asString()).isEqualTo("Large Banana");
		assertThat(entry.path("estimated").booleanValue()).isTrue();
		assertThat(entry.path("productId").isNull()).isTrue();
		assertThat(entry.path("amount").isNull()).isTrue();
		assertThat(entry.path("eatenAt").asString()).isEqualTo("2026-12-29T07:15:00Z");
		assertThat(result.path("day").path("estimatedCount").intValue()).isEqualTo(1);
		assertThat(result.path("day").path("kcal").path("consumed").intValue()).isEqualTo(135);
		assertThat(values(id)).isEqualTo("134.50 1.65 34.01 0.00");
		assertThat(localDate(id)).isEqualTo("2026-12-29");
	}

	@Test
	void editsEstimateAndTimeTogether() {
		String id = log("{" + BANANA + "}");

		JsonNode result = edited(id,
				"{" + estimate("Apple", "50", "0", "12", "0") + ", \"eatenAt\": \"2026-12-28T12:00:00\"}");

		assertThat(result.path("day").path("date").asString()).isEqualTo("2026-12-28");
		assertThat(values(id)).isEqualTo("50.00 0.00 12.00 0.00");
	}

	@Test
	void limitsEstimate() {
		String id = log("{" + BANANA + "}");

		edited(id, "{" + estimate("x".repeat(200), "10000", "1000", "1000", "1000") + "}");
		assertThat(values(id)).isEqualTo("10000.00 1000.00 1000.00 1000.00");
		assertRejected(id, "{" + estimate("x".repeat(201), "10000.01", "1000.01", "1000.01", "1000.01") + "}",
				"estimate.description", "estimate.kcal", "estimate.protein", "estimate.carbs", "estimate.fat");
		assertRejected(id, "{" + estimate(" ", "-1", "-1", "-1", "-1") + "}", "estimate.description", "estimate.kcal",
				"estimate.protein", "estimate.carbs", "estimate.fat");
		// No partial changes.
		assertRejected(id, "{\"estimate\": {\"kcal\": 100}}", "estimate.description", "estimate.protein",
				"estimate.carbs", "estimate.fat");
	}

	// Structure and errors

	@Test
	void rejectsEditThatChangesNothing() {
		String id = log(item(createSkyr(), "250"));

		assertRejected(id, "{}", (String) null);
		assertRejected(id, "{\"amount\": null, \"unit\": null, \"eatenAt\": null, \"estimate\": null}", (String) null);
		for (String body : List.of("", "[]", "null", "{", "{} {}")) {
			assertRejected(id, body, (String) null);
		}
	}

	@Test
	void rejectsFieldsThatDoNotFitTheEntry() {
		String product = log(item(createSkyr(), "250"));
		String estimate = log("{" + BANANA + "}");

		assertRejected(product, "{\"unit\": \"SERVING\"}", "amount");
		assertRejected(product, "{\"unit\": \"BASE\", \"eatenAt\": \"2026-12-28T12:00:00\"}", "amount");
		assertRejected(product, "{" + BANANA + "}", "estimate");
		assertRejected(product, "{" + BANANA + ", \"eatenAt\": \"2026-12-28T12:00:00\"}", "estimate");
		assertRejected(estimate, "{\"amount\": 100}", "amount");
		assertRejected(estimate, "{\"amount\": 1, \"unit\": \"SERVING\"}", "amount", "unit");
		for (String id : List.of(product, estimate)) {
			assertRejected(id, "{\"amount\": 100, " + BANANA + "}", (String) null);
			assertRejected(id, "{\"unit\": \"BASE\", " + BANANA + "}", (String) null);
		}
	}

	@Test
	void rejectsUnknownFieldsOnEveryLevel() {
		String id = log("{" + BANANA + "}");

		assertRejected(id, "{" + BANANA.replace("}", ", \"fiber\": 1}") + ", \"note\": \"x\"}", "note",
				"estimate.fiber");
		assertRejected(id, "{\"eatenAt\": \"2026-12-28T12:00:00\", \"name\": \"Apple\"}", "name");
	}

	@Test
	void reportsAllErrorsTogether() {
		String id = log("{" + BANANA + "}");

		assertRejected(id, """
				{"unit": "G", "eatenAt": "yesterday", "extra": 1, \
				"estimate": {"description": "", "kcal": "1", "protein": -1, "carbs": 1, "fat": 1}}""", "unit",
				"estimate.kcal", "eatenAt", "estimate.description", "estimate.protein", "extra");
		assertRejected(id, "{\"amount\": 0, \"eatenAt\": \"2030-01-01T00:00:00\"}", "eatenAt", "amount");
	}

	/** Not a second one about a missing value. */
	@Test
	void reportsWrongTypesOnce() {
		String id = log(item(createSkyr(), "250"));

		assertRejected(id, "{\"amount\": \"100\", \"unit\": \"BASE\"}", "amount");
		assertRejected(id, "{\"amount\": {}}", "amount");
		assertRejected(id, "{\"unit\": \"base\"}", "unit");
		assertRejected(id, "{\"estimate\": \"Banana\"}", "estimate");
		assertInvalid(patch(ENTRIES + "text", "{\"amount\": 1}"), "id");
		assertInvalid(delete(ENTRIES + "text"), "id");
	}

	@Test
	void acceptsOnlyJsonAndDocumentedMethods() {
		String id = log("{" + BANANA + "}");
		String row = row(id);

		assertProblem(get(ENTRIES + id), 405, "REQUEST_NOT_SUPPORTED");
		assertProblem(put(ENTRIES + id, "{}"), 405, "REQUEST_NOT_SUPPORTED");
		assertProblem(send(request(ENTRIES + id).header("Content-Type", "text/plain")
			.method("PATCH", BodyPublishers.ofString("{" + BANANA + "}"))), 415, "REQUEST_NOT_SUPPORTED");
		assertProblem(send(request(ENTRIES + id).header("Accept", "text/plain").DELETE()), 406,
				"REQUEST_NOT_SUPPORTED");
		assertThat(row(id)).isEqualTo(row);
	}

	// Timestamps and replays

	@Test
	void setsUpdatedAtAndKeepsCreatedAt() {
		String id = log(item(createSkyr(), "250"));

		edited(id, "{\"amount\": 100}");
		assertThat(timestamps(id)).isEqualTo("07:15:00 08:15:00");
		this.clock.set("2026-12-29T09:00:00Z");
		assertThat(patch(ENTRIES + id, "{\"eatenAt\": \"2026-12-29T07:00:00Z\"}").statusCode()).isEqualTo(200);
		assertThat(timestamps(id)).isEqualTo("07:15:00 09:00:00");
	}

	@Test
	void replayReturnsEditedEntriesAndDoesNotRecreateDeletedOnes() {
		String body = """
				{"idempotencyKey": "example-key-1", "items": [{"productId": "%s", "amount": 250}, {%s}, {%s}]}"""
			.formatted(createSkyr(), BANANA, BANANA);
		JsonNode entries = json(post(MEALS, body)).path("entries");
		JsonNode amount = edited(entries.get(0).path("id").asString(), "{\"amount\": 100}").path("entry");
		JsonNode estimate = edited(entries.get(1).path("id").asString(),
				"{" + estimate("Apple", "50", "0", "12", "0") + "}")
			.path("entry");
		assertThat(delete(ENTRIES + entries.get(2).path("id").asString()).statusCode()).isEqualTo(200);

		HttpResponse<String> replay = post(MEALS, body);

		assertThat(replay.statusCode()).as(replay.body()).isEqualTo(200);
		assertThat(json(replay).path("replayed").booleanValue()).isTrue();
		assertThat(json(replay).path("entries").values()).containsExactly(amount, estimate);
		assertThat(json(replay).path("day").path("kcal").path("consumed").intValue()).isEqualTo(113);
		assertThat(count("meal_entry")).isEqualTo(2);
	}

	// Helpers

	private UUID createSkyr() {
		return createProduct("Skyr Natur", "G", "63", "11", "4", "0.2", "150");
	}

	private JsonNode logAll(String... items) {
		HttpResponse<String> response = post(MEALS, "{\"idempotencyKey\": \"" + UUID.randomUUID() + "\", \"items\": ["
				+ String.join(", ", items) + "]}");
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		return json(response).path("entries");
	}

	private String log(String item) {
		return logAll(item).get(0).path("id").asString();
	}

	private HttpResponse<String> edit(String id, String body) {
		this.clock.set("2026-12-29T08:15:00Z");
		return patch(ENTRIES + id, body);
	}

	private JsonNode edited(String id, String body) {
		HttpResponse<String> response = edit(id, body);
		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		return json(response);
	}

	/** Also checks that the whole row is unchanged, including updated_at. */
	private void assertRejected(String id, String body, String... fields) {
		String row = row(id);
		this.clock.set("2026-12-29T08:15:00Z");
		assertInvalid(patch(ENTRIES + id, body), fields);
		assertThat(row(id)).isEqualTo(row);
	}

	private void assertInvalid(HttpResponse<String> response, String... fields) {
		JsonNode problem = assertProblem(response, 400, "VALIDATION_FAILED");
		assertThat(problem.path("errors").values())
			.extracting((error) -> error.path("field").isNull() ? null : error.path("field").asString())
			.containsExactly(fields);
	}

	private static String day(String date, String kcal, String protein, String carbs, String fat, int entryCount,
			int estimatedCount) {
		String progress = "{\"consumed\":%s,\"target\":null,\"remaining\":null,\"percent\":null}";
		return """
				{"date":"%s","timezone":"Europe/Berlin","updatedAt":"2026-12-29T08:15:00Z","kcal":%s,"protein":%s,\
				"carbs":%s,"fat":%s,"targetsSet":false,"entryCount":%d,"estimatedCount":%d}""".formatted(date, progress.formatted(kcal),
				progress.formatted(protein), progress.formatted(carbs), progress.formatted(fat), entryCount,
				estimatedCount);
	}

	private static String item(UUID productId, String amount) {
		return "{\"productId\": \"" + productId + "\", \"amount\": " + amount + "}";
	}

	/** Only the field, without braces around it. */
	private static String estimate(String description, String kcal, String protein, String carbs, String fat) {
		return """
				"estimate": {"description": "%s", "kcal": %s, "protein": %s, "carbs": %s, "fat": %s}"""
			.formatted(description, kcal, protein, carbs, fat);
	}

	private String row(String id) {
		return query("meal_entry::text", id);
	}

	/** Amount and totals. An estimate has no amount. */
	private String values(String id) {
		return query("concat_ws(' | ', amount, concat_ws(' ', kcal, protein, carbs, fat))", id);
	}

	private String snapshot(String id) {
		return query("""
				concat_ws(' ', name, product_id, basis, kcal_per_100, protein_per_100, carbs_per_100, fat_per_100)""",
				id);
	}

	private String localDate(String id) {
		return query("local_date::text", id);
	}

	private String timestamps(String id) {
		return query("""
				concat_ws(' ', to_char(created_at AT TIME ZONE 'UTC', 'HH24:MI:SS'),
				    to_char(updated_at AT TIME ZONE 'UTC', 'HH24:MI:SS'))""", id);
	}

	private String query(String expression, String id) {
		return this.jdbcTemplate.queryForObject("SELECT " + expression + " FROM meal_entry WHERE id = ?::uuid",
				String.class, id);
	}

	private int count(String table) {
		return this.jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
	}

}
