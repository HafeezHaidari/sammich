package sammich.mcp;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** Start dates, history and warnings of targets, through MCP and REST. Today is 2026-12-29. */
class PlanTargetsTests extends McpTests {

	private static final String TARGETS = "/api/v1/targets";

	private static final String HISTORY = TARGETS + "/history";

	private static String values(JsonNode targets) {
		return targets.path("effectiveFrom").asString("null") + " " + targets.path("kcal") + " " + targets.path("protein")
				+ " " + targets.path("carbs") + " " + targets.path("fat");
	}

	private List<String> stored() {
		return this.jdbcTemplate.queryForList("SELECT effective_from::text FROM targets ORDER BY 1", String.class);
	}

	// Start date

	@ParameterizedTest
	@ValueSource(strings = { "2026-12-29", "2026-12-30", "2027-12-29" })
	void acceptsStartDate(String date) {
		String body = "{\"kcal\": 2200, \"effectiveFrom\": \"" + date + "\"}";

		JsonNode changed = callJson("set_targets", body);

		assertThat(values(changed.path("targets"))).isEqualTo(date + " 2200 null null null");
		// The summary is that of today, whenever the targets start.
		assertThat(changed.path("day")).isEqualTo(json(get("/api/v1/summary/today")));
		assertThat(changed.path("day").path("targetsSet").booleanValue()).isEqualTo(date.equals("2026-12-29"));
		assertThat(json(put(TARGETS, body)).path("targets")).isEqualTo(changed.path("targets"));
		assertThat(stored()).containsExactly(date);
	}

	@ParameterizedTest
	@ValueSource(strings = { "2026-12-28", "2027-12-30", "2026-02-30", "30.12.2026", "", "+12026-12-30" })
	void rejectsStartDate(String date) {
		String body = "{\"kcal\": 2200, \"effectiveFrom\": \"" + date + "\"}";

		assertThat(errorsOf("set_targets", body)).singleElement()
			.satisfies((error) -> assertThat(error).startsWith("effectiveFrom: "));
		JsonNode problem = assertProblem(put(TARGETS, body), 400, "VALIDATION_FAILED");
		assertThat(problem.path("errors")).hasSize(1);
		assertThat(problem.path("errors").get(0).path("field").asString()).isEqualTo("effectiveFrom");
		assertThat(stored()).isEmpty();
	}

	@Test
	void omittedValuesComeFromTargetsOfThatDay() {
		insertTargets("2026-12-01", "2000", "100", "200", "60");
		insertTargets("2027-01-10", "2500", "150", null, "80");
		insertTargets("2027-02-01", "3000", "200", "400", "100");

		assertThat(values(callJson("set_targets", "{\"fat\": 75, \"effectiveFrom\": \"2027-01-09\"}").path("targets")))
			.isEqualTo("2027-01-09 2000 100 200 75");
		assertThat(values(callJson("set_targets", "{\"fat\": 90, \"effectiveFrom\": \"2027-01-20\"}").path("targets")))
			.isEqualTo("2027-01-20 2500 150 null 90");
		// A second call for the same day keeps what the first one set.
		assertThat(
				values(callJson("set_targets", "{\"carbs\": 250, \"effectiveFrom\": \"2027-01-20\"}").path("targets")))
			.isEqualTo("2027-01-20 2500 150 250 90");
		assertThat(stored()).containsExactly("2026-12-01", "2027-01-09", "2027-01-10", "2027-01-20", "2027-02-01");
	}

	@Test
	void putReplacesUpcomingTargetsCompletely() {
		put(TARGETS, "{\"kcal\": 2200, \"protein\": 150, \"effectiveFrom\": \"2027-01-20\"}");
		put(TARGETS, "{\"kcal\": 2000, \"effectiveFrom\": \"2027-01-20\"}");

		assertThat(values(json(get(HISTORY)).path("upcoming").get(0))).isEqualTo("2027-01-20 2000 null null null");
		assertThat(stored()).containsExactly("2027-01-20");
	}

	@Test
	void upcomingTargetsStayWhenTodayChanges() {
		callText("set_targets", "{\"kcal\": 2500, \"effectiveFrom\": \"2027-01-20\"}");

		callText("set_targets", "{\"kcal\": 2200}");
		put(TARGETS, "{\"kcal\": 2100, \"fat\": 70}");

		assertThat(values(json(get(TARGETS)))).isEqualTo("2026-12-29 2100 null null 70");
		assertThat(values(json(get(HISTORY)).path("upcoming").get(0))).isEqualTo("2027-01-20 2500 null null null");
	}

	/** 2026-12-23 is a Wednesday. */
	@Test
	void changeOnWednesdayKeepsDaysBefore() {
		this.clock.set("2026-12-22T12:00:00Z");
		callText("set_targets", "{\"kcal\": 2500, \"protein\": 120}");
		this.clock.set("2026-12-23T12:00:00Z");
		callText("set_targets", "{\"kcal\": 2200}");
		this.clock.set("2026-12-27T12:00:00Z");

		List<String> week = new ArrayList<>();
		for (JsonNode day : json(get("/api/v1/days?from=2026-12-21&to=2026-12-27")).path("days")) {
			week.add(day.path("date").asString() + " " + day.path("targetsSet") + " " + day.path("kcal").path("target") + " "
					+ day.path("protein").path("target"));
		}

		assertThat(week).containsExactly("2026-12-21 false null null", "2026-12-22 true 2500 120",
				"2026-12-23 true 2200 120", "2026-12-24 true 2200 120", "2026-12-25 true 2200 120",
				"2026-12-26 true 2200 120", "2026-12-27 true 2200 120");
	}

	// Warnings

	@ParameterizedTest
	@CsvSource({ "1200, ", "1199.9, LOW_ENERGY", "1199.95, ", "800, LOW_ENERGY" })
	void warnsAboutLowEnergy(String kcal, String warning) {
		assertWarnings("{\"kcal\": " + kcal + "}", warning);
	}

	/** The difference may be the larger of 50 kcal and 5% of the kcal value. */
	@ParameterizedTest
	@CsvSource({
			// 4 x 100 + 4 x 125 + 9 x 10 = 990. At most 50 kcal, because 5% is less.
			"940, 100, 125, 10, LOW_ENERGY", "939.9, 100, 125, 10, TARGETS_MISMATCH LOW_ENERGY",
			// 4 x 100 + 4 x 100 + 9 x 50 = 1250. 5% of 1315.7 is 65.785, and of 1315.8 it is 65.79.
			"1315.7, 100, 100, 50, ", "1315.8, 100, 100, 50, TARGETS_MISMATCH", "1200, 100, 100, 50, ",
			// 4 x 150 + 4 x 200 + 9 x 60 = 1940. 5% of 2000 is 100, and of 1847.6 it is 92.38.
			"2042.1, 150, 200, 60, ", "2042.2, 150, 200, 60, TARGETS_MISMATCH", "1847.7, 150, 200, 60, ",
			"1847.6, 150, 200, 60, TARGETS_MISMATCH",
			// Not all four values
			"2000, 10, 10, null, ", "2000, null, 10, 10, ", "2000, 10, null, 10, ", "null, 10, 10, 10, " })
	void warnsAboutMismatch(String kcal, String protein, String carbs, String fat, String warnings) {
		assertWarnings("{\"kcal\": %s, \"protein\": %s, \"carbs\": %s, \"fat\": %s}".formatted(kcal, protein, carbs, fat),
				warnings);
	}

	private void assertWarnings(String body, String expected) {
		JsonNode mcp = callJson("set_targets", body).path("warnings");
		JsonNode rest = json(put(TARGETS, body)).path("warnings");

		assertThat(mcp).isEqualTo(rest);
		assertThat(mcp.values()).extracting((warning) -> warning.path("code").asString())
			.containsExactly((expected != null) ? expected.split(" ") : new String[0]);
		assertThat(mcp.values()).allSatisfy((warning) -> assertThat(warning.path("message").asString()).isNotBlank());
	}

	/** The warning is about what applies then, not only about the values of the call. */
	@Test
	void warningsIncludeKeptValues() {
		insertTargets("2026-12-01", "2000", "100", "200", "60");

		assertThat(callJson("set_targets", "{\"fat\": 160}").path("warnings").get(0).path("code").asString())
			.isEqualTo("TARGETS_MISMATCH");
	}

	@Test
	void rejectsLessThan800Kcal() {
		assertThat(errorsOf("set_targets", "{\"kcal\": 799}")).singleElement()
			.satisfies((error) -> assertThat(error).startsWith("kcal: must be at least 800"));
		assertProblem(put(TARGETS, "{\"kcal\": 799}"), 400, "VALIDATION_FAILED");
		assertThat(stored()).isEmpty();
	}

	// History

	private String history() {
		String text = callText("get_targets", "{}");
		HttpResponse<String> response = get(HISTORY);
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
		assertThat(response.body()).isEqualTo(text);
		return text;
	}

	@Test
	void historyWithoutTargets() {
		assertThat(history()).isEqualTo("{\"current\":null,\"upcoming\":[],\"history\":[]}");
	}

	@Test
	void historyWithOnlyUpcomingTargets() {
		insertTargets("2026-12-30", "2200", null, null, null);

		assertThat(history()).isEqualTo("""
				{"current":null,"upcoming":[{"effectiveFrom":"2026-12-30","kcal":2200,"protein":null,"carbs":null,\
				"fat":null}],"history":[]}""");
	}

	@Test
	void historyWithCurrentUpcomingAndPastTargets() {
		insertTargets("2026-11-01", "2500", null, null, null);
		insertTargets("2027-02-01", "2100", null, null, null);
		insertTargets("2026-12-29", "2200", "150", null, "70.5");
		insertTargets("2026-12-30", "2300", null, null, null);

		String current = """
				{"effectiveFrom":"2026-12-29","kcal":2200,"protein":150,"carbs":null,"fat":70.5}""";
		String other = """
				{"effectiveFrom":"%s","kcal":%s,"protein":null,"carbs":null,"fat":null}""";
		assertThat(history()).isEqualTo("{\"current\":" + current + ",\"upcoming\":[" + other.formatted("2026-12-30", 2300)
				+ "," + other.formatted("2027-02-01", 2100) + "],\"history\":[" + current + ","
				+ other.formatted("2026-11-01", 2500) + "]}");
	}

	@Test
	void historyHasAtMost100Targets() {
		insertDailyTargets("2026-09-20", "2026-12-28");
		assertThat(this.json.readTree(history()).path("history")).hasSize(100);

		insertDailyTargets("2026-12-29", "2027-05-01");

		JsonNode history = this.json.readTree(history());
		assertThat(history.path("history")).hasSize(100);
		assertThat(history.path("history").get(0)).isEqualTo(history.path("current"));
		assertThat(history.path("history").get(0).path("effectiveFrom").asString()).isEqualTo("2026-12-29");
		assertThat(history.path("history").get(99).path("effectiveFrom").asString()).isEqualTo("2026-09-21");
		// Upcoming targets are not limited.
		assertThat(history.path("upcoming")).hasSize(123);
		assertThat(history.path("upcoming").get(0).path("effectiveFrom").asString()).isEqualTo("2026-12-30");
	}

	private void insertDailyTargets(String from, String to) {
		this.jdbcTemplate.update("""
				INSERT INTO targets (effective_from, kcal)
				SELECT ?::date + n, 2200 FROM generate_series(0, ?::date - ?::date) n""", from, to, from);
	}

	// Deleting

	@Test
	void deletesUpcomingTargets() {
		insertTargets("2026-12-29", "2200", null, null, null);
		insertTargets("2026-12-30", "2300", null, null, null);

		HttpResponse<String> response = delete(TARGETS + "/2026-12-30");

		assertThat(response.statusCode()).isEqualTo(204);
		assertThat(response.body()).isEmpty();
		assertThat(stored()).containsExactly("2026-12-29");
		assertProblem(delete(TARGETS + "/2026-12-30"), 404, "NOT_FOUND");
	}

	@ParameterizedTest
	@ValueSource(strings = { "2026-12-29", "2026-12-01", "2026-12-02", "2026-12-31", "2099-12-31" })
	void deletesNoCurrentPastOrUnknownTargets(String date) {
		insertTargets("2026-12-01", "2100", null, null, null);
		insertTargets("2026-12-29", "2200", null, null, null);
		insertTargets("2026-12-30", "2300", null, null, null);

		assertProblem(delete(TARGETS + "/" + date), 404, "NOT_FOUND");

		assertThat(stored()).containsExactly("2026-12-01", "2026-12-29", "2026-12-30");
	}

	@ParameterizedTest
	@ValueSource(strings = { "tomorrow", "2026-02-30", "30.12.2026", "1999-12-31", "2100-01-01", "%2B999999999-12-31" })
	void rejectsInvalidDateToDelete(String date) {
		JsonNode problem = assertProblem(delete(TARGETS + "/" + date), 400, "VALIDATION_FAILED");

		assertThat(problem.path("errors")).hasSize(1);
		assertThat(problem.path("errors").get(0).path("field").asString()).isEqualTo("date");
	}

	// Targets are optional

	@Test
	void everythingWorksWithoutTargets() {
		String item = "{\"items\": [{\"productId\": \"" + createSkyr() + "\", \"amount\": 100}]}";

		JsonNode logged = callJson("log_meal", item);
		String id = logged.path("entries").get(0).path("id").asString();
		JsonNode edited = callJson("update_entry", "{\"entryId\": \"" + id + "\", \"amount\": 200}");
		JsonNode day = callJson("get_day", "{}");
		JsonNode today = json(get("/api/v1/summary/today"));
		JsonNode deleted = callJson("delete_entry", "{\"entryId\": \"" + id + "\"}");

		for (JsonNode summary : List.of(logged.path("day"), edited.path("day"), day, today, deleted.path("day"))) {
			assertThat(summary.path("targetsSet").toString()).isEqualTo("false");
			assertThat(summary.path("kcal").path("target").isNull()).isTrue();
		}
		assertThat(day.path("kcal").path("consumed").intValue()).isEqualTo(126);
	}

	@ParameterizedTest
	@ValueSource(strings = { "kcal", "protein", "carbs", "fat" })
	void oneValueIsEnoughForTargetsSet(String field) {
		assertThat(callJson("set_targets", "{\"" + field + "\": 1000}").path("day").path("targetsSet").toString())
			.isEqualTo("true");
	}

	@Test
	void removedTargetsAreNotSet() {
		insertTargets("2026-12-01", "2200", null, null, null);
		put(TARGETS, "{}");

		assertThat(json(get("/api/v1/summary/today")).path("targetsSet").toString()).isEqualTo("false");
		assertThat(callJson("get_day", "{\"date\": \"2026-12-28\"}").path("targetsSet").toString()).isEqualTo("true");
	}

}
