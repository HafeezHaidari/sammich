package sammich.meal;

import java.util.UUID;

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
		JsonNode targets = json(put("/api/v1/targets", "{\"kcal\": 2200}")).path("targets");

		assertThat(summary.path("date").asString()).isEqualTo("2026-12-30");
		assertThat(summary.path("timezone").asString()).isEqualTo("Pacific/Auckland");
		assertThat(summary.path("updatedAt").asString()).isEqualTo("2026-12-29T18:42:00Z");
		assertThat(targets.path("effectiveFrom").asString()).isEqualTo("2026-12-30");
	}

	/** The entry was logged while the timezone was Berlin, where this instant is still 29 December. */
	@Test
	void editKeepsDayUnlessTheTimeChanges() {
		this.clock.set("2026-12-29T18:42:00Z");
		UUID product = createProduct("Skyr Natur", "G", "63", "11", "4", "0.2", "150");
		String item = "{\"productId\": \"" + product + "\", \"amount\": 250}";
		JsonNode meal = json(post("/api/v1/meals", "{\"idempotencyKey\": \"example-key-1\", \"items\": [" + item + "]}"));
		String path = "/api/v1/entries/" + meal.path("entries").get(0).path("id").asString();
		this.jdbcTemplate.update("UPDATE meal_entry SET local_date = '2026-12-29'");

		JsonNode amount = json(patch(path, "{\"amount\": 100}"));

		assertThat(amount.path("day").path("date").asString()).isEqualTo("2026-12-29");
		assertThat(amount.path("day").path("kcal").path("consumed").intValue()).isEqualTo(63);
		assertThat(localDate()).isEqualTo("2026-12-29");

		// The same time given explicitly is read in the timezone that is configured now.
		JsonNode time = json(patch(path, "{\"eatenAt\": \"2026-12-29T18:42:00Z\"}"));

		assertThat(time.path("day").path("date").asString()).isEqualTo("2026-12-30");
		assertThat(localDate()).isEqualTo("2026-12-30");
	}

	private String localDate() {
		return this.jdbcTemplate.queryForObject("SELECT local_date::text FROM meal_entry", String.class);
	}

}
