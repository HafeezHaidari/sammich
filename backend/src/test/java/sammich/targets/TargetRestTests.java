package sammich.targets;

import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
import static org.assertj.core.api.Assertions.tuple;

@Import(TestClock.Configuration.class)
class TargetRestTests extends RestTests {

	private static final String TARGETS = "/api/v1/targets";

	private static final String NONE = """
			{"effectiveFrom":null,"kcal":null,"protein":null,"carbs":null,"fat":null}""";

	/** The example from the architecture document. */
	private static final String EXAMPLE = """
			{"effectiveFrom":"2026-12-29","kcal":2200,"protein":150,"carbs":null,"fat":70}""";

	@Autowired
	private TestClock clock;

	@BeforeEach
	void setClock() {
		this.clock.set("2026-12-29T18:42:00Z");
	}

	@Test
	void writesAndReadsTargetsWithDocumentedJson() {
		assertThat(get(TARGETS).body()).isEqualTo(NONE);

		HttpResponse<String> saved = put(TARGETS,
				"{\"kcal\": 2200.00, \"protein\": 1.5e2, \"carbs\": null, \"fat\": 70}");
		HttpResponse<String> read = get(TARGETS);

		for (HttpResponse<String> response : List.of(saved, read)) {
			assertThat(response.statusCode()).isEqualTo(200);
			assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
		}
		assertThat(saved.body()).isEqualTo(saved(EXAMPLE));
		assertThat(read.body()).isEqualTo(EXAMPLE);
	}

	@Test
	void secondPutOnSameDayReplacesAllValues() {
		put(TARGETS, "{\"kcal\": 2200, \"protein\": 150, \"fat\": 70}");

		String replaced = """
				{"effectiveFrom":"2026-12-29","kcal":2000,"protein":null,"carbs":180.5,"fat":null}""";
		assertThat(put(TARGETS, "{\"kcal\": 2000, \"carbs\": 180.5}").body()).isEqualTo(saved(replaced));
		assertThat(get(TARGETS).body()).isEqualTo(replaced);
		assertThat(countTargets()).isEqualTo(1);
	}

	@Test
	void newTargetsApplyFromTodayOn() {
		this.clock.set("2026-12-20T12:00:00Z");
		put(TARGETS, "{\"kcal\": 2200}");
		this.clock.set("2026-12-29T12:00:00Z");
		assertThat(json(get(TARGETS)).path("effectiveFrom").asString()).isEqualTo("2026-12-20");
		put(TARGETS, "{\"kcal\": 1800}");

		assertThat(kcalTarget("2026-12-19").isNull()).isTrue();
		assertThat(kcalTarget("2026-12-20").toString()).isEqualTo("2200");
		assertThat(kcalTarget("2026-12-28").toString()).isEqualTo("2200");
		assertThat(kcalTarget("2026-12-29").toString()).isEqualTo("1800");
		assertThat(kcalTarget("2027-06-01").toString()).isEqualTo("1800");
		assertThat(json(get("/api/v1/days?from=2026-12-19&to=2026-12-29")).path("days").values())
			.extracting((day) -> day.path("kcal").path("target").toString())
			.containsExactly("null", "2200", "2200", "2200", "2200", "2200", "2200", "2200", "2200", "2200", "1800");
		assertThat(countTargets()).isEqualTo(2);
	}

	@Test
	void emptyObjectRemovesAllTargetsFromTodayOn() {
		insertTargets("2026-12-01", "2200", "150", "200", "70");

		String removed = NONE.replace("\"effectiveFrom\":null", "\"effectiveFrom\":\"2026-12-29\"");
		assertThat(put(TARGETS, "{}").body()).isEqualTo(saved(removed));
		assertThat(get(TARGETS).body()).isEqualTo(removed);
		assertThat(kcalTarget("2026-12-28").toString()).isEqualTo("2200");
		assertThat(kcalTarget("2026-12-29").isNull()).isTrue();
	}

	@Test
	void ignoresTargetsOfLaterDays() {
		insertTargets("2026-12-30", "2200", null, null, null);

		assertThat(get(TARGETS).body()).isEqualTo(NONE);
	}

	@Test
	void acceptsBothOfTwoSimultaneousRequests() {
		// Repeated, because a single pair may not overlap. The table is emptied, so both try to insert.
		for (int i = 0; i < 20; i++) {
			this.jdbcTemplate.update("DELETE FROM targets");
			CyclicBarrier start = new CyclicBarrier(2);
			List<HttpResponse<String>> responses;
			try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
				List<CompletableFuture<HttpResponse<String>>> requests = List.of(
						CompletableFuture.supplyAsync(() -> putAfter(start, "{\"kcal\": 2000, \"fat\": 60}"), executor),
						CompletableFuture.supplyAsync(() -> putAfter(start, "{\"kcal\": 1800, \"fat\": 50}"), executor));
				responses = requests.stream().map(CompletableFuture::join).toList();
			}

			assertThat(responses).extracting(HttpResponse::statusCode).containsExactly(200, 200);
			assertThat(responses).extracting((response) -> json(response).path("targets").path("kcal").intValue())
				.containsExactly(2000, 1800);
			assertThat(countTargets()).isEqualTo(1);
			// One of the two requests won completely.
			assertThat(responses).extracting(HttpResponse::body).contains(saved(get(TARGETS).body()));
		}
	}

	// Limits and errors

	@ParameterizedTest
	@CsvSource({ "0.05, 0.1", "0.1, 0.1", "2200.04, 2200", "2200.05, 2200.1", "100000, 100000",
			"100000.04, 100000" })
	void roundsAcceptedTargets(String value, String stored) {
		for (String field : List.of("protein", "carbs", "fat")) {
			HttpResponse<String> response = put(TARGETS, "{\"" + field + "\": " + value + "}");

			assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
			assertThat(response.body()).contains("\"" + field + "\":" + stored);
		}
	}

	@ParameterizedTest
	@CsvSource({ "799.95, 800", "800, 800", "2200.04, 2200", "2200.05, 2200.1", "100000, 100000",
			"100000.04, 100000" })
	void roundsAcceptedEnergy(String value, String stored) {
		HttpResponse<String> response = put(TARGETS, "{\"kcal\": " + value + "}");

		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		assertThat(response.body()).contains("\"kcal\":" + stored + ",");
	}

	@ParameterizedTest
	@ValueSource(strings = { "799", "799.94", "0.1" })
	void rejectsUnsafeEnergy(String value) {
		JsonNode problem = assertProblem(put(TARGETS, "{\"kcal\": " + value + "}"), 400, "VALIDATION_FAILED");

		assertThat(problem.path("errors")).hasSize(1);
		assertThat(problem.path("errors").get(0).path("field").asString()).isEqualTo("kcal");
		assertThat(problem.path("errors").get(0).path("message").asString()).startsWith("must be at least 800, because");
		assertThat(countTargets()).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "0.04", "-1", "100000.05", "100001", "1e1000000000", "1e-1000000000", "\"2200\"" })
	void rejectsTarget(String value) {
		for (String field : List.of("kcal", "protein", "carbs", "fat")) {
			JsonNode problem = assertProblem(put(TARGETS, "{\"" + field + "\": " + value + "}"), 400,
					"VALIDATION_FAILED");

			assertThat(problem.path("errors").values()).extracting((error) -> error.path("field").asString())
				.containsExactly(field);
		}
		assertThat(countTargets()).isZero();
	}

	@Test
	void reportsAllErrorsTogether() {
		JsonNode problem = assertProblem(
				put(TARGETS, "{\"effectiveFrom\": \"2026-12-28\", \"kcal\": 0, \"protein\": true, \"fibre\": 30}"), 400,
				"VALIDATION_FAILED");

		assertThat(problem.path("errors").values())
			.extracting((error) -> error.path("field").asString(), (error) -> error.path("message").asString())
			.containsExactlyInAnyOrder(tuple("effectiveFrom",
					"must be between today, 2026-12-29, and 365 days ahead, 2027-12-29. Past days keep their targets"),
					tuple("kcal", "must be at least 800 and at most 100000"), tuple("protein", "must be a number"),
					tuple("fibre", "is not a known field"));
		assertThat(countTargets()).isZero();
	}

	@Test
	void rejectsUnsupportedMethodAndMediaTypes() {
		assertProblem(post(TARGETS, "{}"), 405, "REQUEST_NOT_SUPPORTED");
		assertProblem(send(request(TARGETS).header("Content-Type", "text/plain").PUT(BodyPublishers.ofString("{}"))),
				415, "REQUEST_NOT_SUPPORTED");
		assertProblem(send(request(TARGETS).header("Content-Type", "application/json")
			.header("Accept", "text/html")
			.PUT(BodyPublishers.ofString("{}"))), 406, "REQUEST_NOT_SUPPORTED");
		assertThat(countTargets()).isZero();
	}

	private HttpResponse<String> putAfter(CyclicBarrier start, String json) {
		try {
			start.await();
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
		return put(TARGETS, json);
	}

	/** The response of PUT without warnings. */
	private static String saved(String targets) {
		return "{\"targets\":" + targets + ",\"warnings\":[]}";
	}

	private JsonNode kcalTarget(String date) {
		return json(get("/api/v1/days/" + date)).path("kcal").path("target");
	}

	private int countTargets() {
		return this.jdbcTemplate.queryForObject("SELECT count(*) FROM targets", Integer.class);
	}

}
