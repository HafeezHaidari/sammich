package sammich.meal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

import sammich.RestTests;
import sammich.TestClock;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs the application in a timezone that is twelve hours ahead of Berlin in winter. */
@Import(TestClock.Configuration.class)
@TestPropertySource(properties = "SAMMICH_TIMEZONE=Pacific/Auckland")
class OtherTimezoneTests extends RestTests {

	@Autowired
	private TestClock clock;

	/** At this instant it is still 29 December in Berlin, see {@link DayRestTests}. */
	@Test
	void usesConfiguredTimezoneForToday() {
		this.clock.set("2026-12-29T18:42:00Z");

		JsonNode summary = json(get("/api/v1/summary/today"));
		JsonNode targets = json(put("/api/v1/targets", "{\"kcal\": 2200}"));

		assertThat(summary.path("date").asString()).isEqualTo("2026-12-30");
		assertThat(summary.path("timezone").asString()).isEqualTo("Pacific/Auckland");
		assertThat(summary.path("updatedAt").asString()).isEqualTo("2026-12-29T18:42:00Z");
		assertThat(targets.path("effectiveFrom").asString()).isEqualTo("2026-12-30");
	}

}
