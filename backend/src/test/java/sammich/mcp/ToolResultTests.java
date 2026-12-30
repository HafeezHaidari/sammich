package sammich.mcp;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** Successful calls. Their results are compared with the REST responses for the same data. */
class ToolResultTests extends McpTests {

	private static final String SKYR = """
			{"name": "Skyr Natur", "brand": "Example Dairy", "basis": "G", "kcal": 94.5, "protein": 16.5, "carbs": 6, \
			"fat": 0.3, "fibre": null, "valuesPer": 150, "servingSize": 150}""";

	private static final String ESTIMATE = """
			{"estimate": {"description": "Banana", "kcal": 105, "protein": 1.3, "carbs": 27, "fat": 0.4}}""";

	private static String skyrAndBanana(UUID product, String key) {
		return """
				{"idempotencyKey": "%s", "eatenAt": "2026-12-29T08:15:00", "items": [\
				{"productId": "%s", "amount": 250.5}, %s]}""".formatted(key, product, ESTIMATE);
	}

	@Test
	void saveProductGivesSameResultAsRest() {
		String kilojoules = SKYR.replace("94.5", "395.4");
		JsonNode rest = json(post("/api/v1/products", kilojoules));
		this.jdbcTemplate.execute("TRUNCATE product CASCADE");

		JsonNode created = callJson("save_product", kilojoules);

		assertThat(created.propertyNames()).containsExactly("status", "product", "warnings", "candidates");
		assertThat(created.path("status").asString()).isEqualTo("SAVED");
		assertThat(withoutIds(created.path("product").toString())).isEqualTo(withoutIds(rest.path("product").toString()));
		assertThat(created.path("warnings")).isEqualTo(rest.path("warnings")).hasSize(1);
		assertThat(created.path("candidates").isArray()).isTrue();
		assertThat(created.path("candidates")).isEmpty();

		String id = created.path("product").path("id").asString();
		JsonNode replaced = callJson("save_product", SKYR.replace("{", "{\"productId\": \"" + id + "\", "));

		assertThat(replaced.path("status").asString()).isEqualTo("SAVED");
		assertThat(replaced.path("warnings")).isEmpty();
		assertThat(replaced.path("product")).isEqualTo(json(get("/api/v1/products/" + id)));
		assertThat(replaced.path("product").path("per100").path("kcal").decimalValue()).isEqualByComparingTo("63");
		assertThat(json(put("/api/v1/products/" + id, SKYR)).path("product")).isEqualTo(replaced.path("product"));
		assertThat(count("product")).isEqualTo(1);
	}

	@Test
	void saveProductReportsDuplicateWithoutStoringIt() {
		callText("save_product", SKYR);

		JsonNode duplicate = callJson("save_product", SKYR.replace("Skyr Natur", "skyr natur"));

		assertThat(duplicate.path("status").asString()).isEqualTo("DUPLICATE");
		assertThat(duplicate.path("product").isNull()).isTrue();
		assertThat(duplicate.path("warnings").isArray()).isTrue();
		assertThat(duplicate.path("warnings")).isEmpty();
		assertThat(duplicate.path("candidates")).hasSize(1)
			.isEqualTo(assertProblem(post("/api/v1/products", SKYR), 409, "DUPLICATE_PRODUCT").path("candidates"));
		assertThat(count("product")).isEqualTo(1);
	}

	@Test
	void searchProductsGivesSameResultAsRest() {
		createProduct("Apfelsaft", "ML", "46", "0.1", "11", "0.1", null);
		UUID skyr = createSkyr();
		callText("log_meal", skyrAndBanana(skyr, "example-key-1"));

		String all = callText("search_products", "{}");
		assertThat(all).isEqualTo(get("/api/v1/products").body());
		assertThat(this.json.readTree(all).path("candidates")).hasSize(2);
		assertThat(this.json.readTree(all).path("candidates").get(0).path("name").asString()).isEqualTo("Skyr Natur");

		String found = callText("search_products", "{\"query\": \"Skir Natur\", \"limit\": 20}");
		assertThat(found).isEqualTo(get("/api/v1/products?query=Skir%20Natur&limit=20").body());
		assertThat(this.json.readTree(found).path("candidates")).hasSize(1);

		assertThat(callJson("search_products", "{\"limit\": 1.0}").path("candidates")).hasSize(1);
		assertThat(callText("search_products", "{\"query\": \"xyz\"}")).isEqualTo("{\"candidates\":[]}");
	}

	@Test
	void logMealGivesSameResultAsRest() {
		insertTargets("2026-12-01", "2200", null, "250", "70");
		UUID skyr = createSkyr();
		String meal = skyrAndBanana(skyr, "example-key-1");
		String rest = post("/api/v1/meals", meal).body();
		emptyMeals();

		String logged = callText("log_meal", meal);

		assertThat(withoutIds(logged)).isEqualTo(withoutIds(rest));
		JsonNode result = this.json.readTree(logged);
		assertThat(result.path("replayed").booleanValue()).isFalse();
		assertThat(result.path("possibleDuplicateOf").isNull()).isTrue();
		assertThat(result.path("entries")).hasSize(2);
		assertThat(result.path("day").has("entries")).isFalse();
	}

	@Test
	void logMealWithSameKeyIsReplayed() {
		String meal = skyrAndBanana(createSkyr(), "example-key-1");
		JsonNode first = callJson("log_meal", meal);

		String replay = callText("log_meal", meal);

		assertThat(this.json.readTree(replay).path("replayed").booleanValue()).isTrue();
		assertThat(this.json.readTree(replay).path("mealLogId")).isEqualTo(first.path("mealLogId"));
		assertThat(this.json.readTree(replay).path("entries")).isEqualTo(first.path("entries"));
		assertThat(post("/api/v1/meals", meal).body()).isEqualTo(replay);
		assertThat(count("meal_log")).isEqualTo(1);
	}

	@Test
	void logMealWithoutKeyIsStoredTwiceAndFlagged() {
		String meal = "{\"items\": [" + ESTIMATE + "]}";
		JsonNode first = callJson("log_meal", meal);
		JsonNode second = callJson("log_meal", meal);

		assertThat(first.path("possibleDuplicateOf").isNull()).isTrue();
		assertThat(first.path("entries").get(0).path("eatenAt").asString()).isEqualTo("2026-12-29T18:42:00Z");
		assertThat(second.path("replayed").booleanValue()).isFalse();
		assertThat(second.path("possibleDuplicateOf")).isEqualTo(first.path("mealLogId"));
		assertThat(second.path("day").path("entryCount").intValue()).isEqualTo(2);
		assertThat(this.jdbcTemplate.queryForList("SELECT idempotency_key FROM meal_log", String.class))
			.containsExactly(null, null);
	}

	@Test
	void logMealStoresIdOfToken() {
		callText("log_meal", "{\"items\": [" + ESTIMATE + "]}");

		assertThat(this.jdbcTemplate.queryForObject("""
				SELECT t.kind FROM meal_log l JOIN access_token t ON t.id = l.access_token_id""", String.class))
			.isEqualTo("ASSISTANT");
	}

	@Test
	void amountsArriveWithAllDigits() {
		UUID skyr = createSkyr();
		String meal = "{\"items\": [{\"productId\": \"" + skyr + "\", \"amount\": %s, \"unit\": \"SERVING\"}]}";

		JsonNode logged = callJson("log_meal", meal.formatted("0.33333333333333333333"));

		assertThat(logged.path("entries").get(0).path("amount").decimalValue()).isEqualByComparingTo("50");
		assertThat(errorsOf("log_meal", meal.formatted("0.333333333333333333333"))).containsExactly(
				"items[0].amount: must have at most 10 digits before and 20 after the decimal point");
	}

	/** The second value has more digits than a binary fraction can hold, and would be read as the first one. */
	@ParameterizedTest
	@ValueSource(strings = { "1.005", "1.00499999999999999999" })
	void amountsAreNotRoundedOnTheWay(String amount) {
		UUID skyr = createSkyr();

		JsonNode logged = callJson("log_meal",
				"{\"items\": [{\"productId\": \"" + skyr + "\", \"amount\": " + amount + "}]}");

		assertThat(logged.path("entries").get(0).path("amount").decimalValue())
			.isEqualByComparingTo(amount.equals("1.005") ? "1.01" : "1");
	}

	@Test
	void getDayGivesSameResultAsRest() {
		insertTargets("2026-12-01", "2200", null, "250", "70");
		callText("log_meal", skyrAndBanana(createSkyr(), "example-key-1"));
		insertEstimate("2026-12-28", "2026-12-28T12:00:00Z", "100.4", "1.25", "2", "3");

		String today = callText("get_day", "{}");

		assertThat(today).isEqualTo(get("/api/v1/days/2026-12-29").body())
			.isEqualTo(callText("get_day", "{\"date\": \"2026-12-29\"}"))
			.isEqualTo(callText("get_day", "{\"date\": null}"));
		assertThat(this.json.readTree(today).path("entries")).hasSize(2);
		assertThat(callText("get_day", "{\"date\": \"2026-12-28\"}")).isEqualTo(get("/api/v1/days/2026-12-28").body())
			.contains("\"entryCount\":1");
	}

	/** 23:30 UTC is already the next day in Berlin. */
	@Test
	void todayIsTheDayInTheConfiguredTimezone() {
		this.clock.set("2026-12-29T23:30:00Z");

		assertThat(callJson("get_day", "{}").path("date").asString()).isEqualTo("2026-12-30");
	}

	@Test
	void updateEntryGivesSameResultAsRest() {
		JsonNode entries = callJson("log_meal", skyrAndBanana(createSkyr(), "example-key-1")).path("entries");
		String product = entries.get(0).path("id").asString();
		String estimate = entries.get(1).path("id").asString();

		for (List<String> change : List.of(List.of(product, "\"amount\": 2, \"unit\": \"SERVING\""),
				List.of(product, "\"amount\": 100.55, \"eatenAt\": \"2026-12-28T12:00:00+01:00\""),
				List.of(estimate, ESTIMATE.substring(1, ESTIMATE.length() - 1).replace("Banana", "Two bananas")))) {
			String id = change.getFirst();
			String updated = callText("update_entry", "{\"entryId\": \"" + id + "\", " + change.getLast() + "}");

			assertThat(updated).isEqualTo(patch("/api/v1/entries/" + id, "{" + change.getLast() + "}").body())
				.startsWith("{\"entry\":{\"id\":\"" + id);
		}
		assertThat(callJson("get_day", "{\"date\": \"2026-12-28\"}").path("entries").get(0).path("amount").decimalValue())
			.isEqualByComparingTo("100.55");
	}

	@Test
	void deleteEntryGivesSameResultAsRest() {
		String meal = skyrAndBanana(createSkyr(), "example-key-1");
		String restId = callJson("log_meal", meal).path("entries").get(0).path("id").asString();
		String rest = delete("/api/v1/entries/" + restId).body();
		emptyMeals();
		String id = callJson("log_meal", meal).path("entries").get(0).path("id").asString();

		String deleted = callText("delete_entry", "{\"entryId\": \"" + id + "\"}");

		assertThat(withoutIds(deleted)).isEqualTo(withoutIds(rest)).startsWith("{\"deleted\":{\"id\":");
		assertThat(count("meal_entry")).isEqualTo(1);
	}

	@Test
	void setTargetsGivesSameResultAsRest() {
		callText("log_meal", "{\"items\": [" + ESTIMATE + "]}");

		JsonNode changed = callJson("set_targets", "{\"kcal\": 2200, \"protein\": 150.55, \"fat\": 70}");

		assertThat(changed.propertyNames()).containsExactly("targets", "warnings", "day");
		assertThat(changed.path("targets")).isEqualTo(json(get("/api/v1/targets")))
			.isEqualTo(json(put("/api/v1/targets", "{\"kcal\": 2200, \"protein\": 150.55, \"fat\": 70}")).path("targets"));
		assertThat(changed.path("targets").path("protein").decimalValue()).isEqualByComparingTo("150.6");
		assertThat(changed.path("targets").path("carbs").isNull()).isTrue();
		assertThat(changed.path("day")).isEqualTo(json(get("/api/v1/summary/today")));
	}

}
