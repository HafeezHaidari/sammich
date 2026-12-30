package sammich.mcp;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** Which targets a change keeps. */
class SetTargetsTests extends McpTests {

	private static String values(JsonNode targets) {
		return targets.path("effectiveFrom").asString("null") + " " + targets.path("kcal") + " " + targets.path("protein")
				+ " " + targets.path("carbs") + " " + targets.path("fat");
	}

	private String set(String arguments) {
		return values(callJson("set_targets", arguments).path("targets"));
	}

	@Test
	void keepsOmittedValuesOfToday() {
		assertThat(set("{\"kcal\": 2200}")).isEqualTo("2026-12-29 2200 null null null");
		assertThat(set("{\"protein\": 150, \"fat\": 70}")).isEqualTo("2026-12-29 2200 150 null 70");
		assertThat(set("{\"kcal\": 2000, \"protein\": null}")).isEqualTo("2026-12-29 2000 150 null 70");
		assertThat(count("targets")).isEqualTo(1);
	}

	@Test
	void keepsOmittedValuesOfEarlierDay() {
		insertTargets("2026-12-01", "2500", "100", "300", "90");
		insertTargets("2026-12-15", "2200", "150", null, "70");
		insertTargets("2026-12-30", "9999", "999", "999", "999");

		assertThat(set("{\"carbs\": 250}")).isEqualTo("2026-12-29 2200 150 250 70");

		// The earlier days stay as they were.
		assertThat(json(get("/api/v1/days/2026-12-28")).path("carbs").path("target").isNull()).isTrue();
		assertThat(json(get("/api/v1/days/2026-12-29")).path("carbs").path("target").intValue()).isEqualTo(250);
		assertThat(count("targets")).isEqualTo(4);
	}

	@Test
	void startsWithRemovedTargets() {
		insertTargets("2026-12-01", "2500", "100", "300", "90");
		insertTargets("2026-12-15", null, null, null, null);

		assertThat(set("{\"fat\": 70}")).isEqualTo("2026-12-29 null null null 70");
	}

	@ParameterizedTest
	@ValueSource(strings = { "{}", "{\"kcal\": null, \"protein\": null, \"carbs\": null, \"fat\": null}" })
	void rejectsCallWithoutValue(String arguments) {
		insertTargets("2026-12-15", "2200", "150", null, "70");

		assertThat(errorsOf("set_targets", arguments))
			.containsExactly("null: At least one of kcal, protein, carbs and fat must be set");
		assertThat(count("targets")).isEqualTo(1);
	}

	/** Odd rounds start without a row for today, so both calls try to insert it. */
	@Test
	void simultaneousChangesOfDifferentValuesBothTakeEffect() {
		for (int i = 0; i < 20; i++) {
			this.jdbcTemplate.execute("TRUNCATE targets");
			insertTargets((i % 2 == 0) ? "2026-12-29" : "2026-12-15", "1000", "100", "100", "100");

			changeTogether("{\"kcal\": 2200}", "{\"protein\": 150}");

			assertThat(values(json(get("/api/v1/targets")))).isEqualTo("2026-12-29 2200 150 100 100");
		}
	}

	private void changeTogether(String... changes) {
		CyclicBarrier start = new CyclicBarrier(changes.length);
		try (ExecutorService executor = Executors.newFixedThreadPool(changes.length)) {
			List.of(changes).stream().map((change) -> CompletableFuture.runAsync(() -> {
				try {
					start.await();
				}
				catch (Exception ex) {
					throw new IllegalStateException(ex);
				}
				callText("set_targets", change);
			}, executor)).toList().forEach(CompletableFuture::join);
		}
	}

}
