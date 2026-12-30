package sammich.mcp;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** The calculation itself is covered by SuggestionRulesTests. */
class SuggestTargetsTests extends McpTests {

	private static final String EXAMPLE = """
			{"heightCm": 180, "weightKg": 85, "birthYear": 1990, "sexForFormula": "MALE", "activityLevel": "LIGHT", \
			"goal": "LOSE", "weeklyRateKg": 0.5}""";

	private static final String TOO_FAST = """
			{"heightCm": 160, "weightKg": 55, "birthYear": 1980, "sexForFormula": "FEMALE", \
			"activityLevel": "SEDENTARY", "goal": "LOSE", "weeklyRateKg": 0.5}""";

	/** The example of the architecture document. */
	@Test
	void returnsDocumentedJson() {
		String text = callText("suggest_targets", EXAMPLE);

		assertThat(text).startsWith("""
				{"saved":false,"targets":{"kcal":2330,"protein":136,"carbs":271,"fat":78},\
				"calculation":{"formula":"Mifflin-St Jeor","age":36,"bmi":26.2,"restingKcal":1800,\
				"activityFactor":1.6,"maintenanceKcal":2880,"adjustmentKcal":-550},"assumptions":["Resting""")
			.endsWith("],\"warnings\":[]}");
		JsonNode assumptions = this.json.readTree(text).path("assumptions");
		assertThat(assumptions.toString()).contains("Mifflin-St Jeor", "within 10%", "year of birth alone", "1.6 for LIGHT",
				"7700 kcal", "slow down", "1.6 g per kg", "30% of the energy", "not medical advice", "pregnancy",
				"breastfeeding", "illness", "eating disorder");
	}

	@Test
	void returnsWarning() {
		JsonNode suggestion = callJson("suggest_targets", """
				{"heightCm": 180, "weightKg": 80, "birthYear": 1947, "sexForFormula": "MALE", "activityLevel": "LIGHT", \
				"goal": "MAINTAIN"}""");

		assertThat(suggestion.path("warnings")).hasSize(1);
		assertThat(suggestion.path("warnings").get(0).propertyNames()).containsExactly("code", "message");
		assertThat(suggestion.path("warnings").get(0).path("code").asString()).isEqualTo("AGE_ABOVE_FORMULA");
		assertThat(suggestion.path("calculation").path("adjustmentKcal").intValue()).isZero();
	}

	@Test
	void warnsAboutKeepingUnderweight() {
		String input = """
				{"heightCm": 200, "weightKg": 73.9, "birthYear": 1990, "sexForFormula": "MALE", "activityLevel": "LIGHT", \
				"goal": %s}""";

		JsonNode warnings = callJson("suggest_targets", input.formatted("\"MAINTAIN\"")).path("warnings");
		assertThat(warnings).hasSize(1);
		assertThat(warnings.get(0).path("code").asString()).isEqualTo("UNDERWEIGHT");
		assertThat(warnings.get(0).path("message").asString()).contains("18.5");

		assertThat(callJson("suggest_targets", input.formatted("\"GAIN\", \"weeklyRateKg\": 0.1")).path("warnings"))
			.isEmpty();
	}

	@Test
	void explainsRejection() {
		assertThat(errorsOf("suggest_targets", TOO_FAST)).singleElement()
			.satisfies((error) -> assertThat(error).startsWith("null: ").contains("1070 kcal", "1200 kcal", "0.38 kg"));
	}

	/** The age counts from the year in the configured timezone. Berlin is already in 2027 here. */
	@Test
	void countsAgeInConfiguredTimezone() {
		this.clock.set("2026-12-31T22:59:59Z");
		assertThat(callJson("suggest_targets", EXAMPLE).path("calculation").path("age").intValue()).isEqualTo(36);
		this.clock.set("2026-12-31T23:00:00Z");
		assertThat(callJson("suggest_targets", EXAMPLE).path("calculation").path("age").intValue()).isEqualTo(37);
	}

	@Test
	void changesNothingInAnyTable() {
		insertTargets("2026-12-01", "2200", "150", null, "70");
		createSkyr();
		insertEstimate("2026-12-29", "2026-12-29T08:00:00Z", "105", "1.3", "27", "0.4");
		// The first call stores when the token was last used.
		callText("get_targets", "{}");
		Map<String, List<Map<String, Object>>> before = allTables();

		callText("suggest_targets", EXAMPLE);
		assertError("suggest_targets", TOO_FAST, "VALIDATION_FAILED");

		assertThat(before).containsKeys("targets", "product", "meal_entry", "meal_log", "access_token");
		assertThat(allTables()).isEqualTo(before);
	}

	private Map<String, List<Map<String, Object>>> allTables() {
		Map<String, List<Map<String, Object>>> tables = new TreeMap<>();
		for (String table : this.jdbcTemplate.queryForList(
				"SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'", String.class)) {
			tables.put(table, this.jdbcTemplate.queryForList("SELECT * FROM " + table + " ORDER BY 1"));
		}
		return tables;
	}

	/** A suggestion can be saved as it is, without a warning. */
	@Test
	void suggestionCanBeSaved() {
		JsonNode suggested = callJson("suggest_targets", EXAMPLE).path("targets");

		JsonNode saved = callJson("set_targets", suggested.toString());

		assertThat(saved.path("warnings")).isEmpty();
		assertThat(saved.path("targets").path("kcal")).isEqualTo(suggested.path("kcal"));
		assertThat(saved.path("day").path("targetsSet").booleanValue()).isTrue();
	}

}
