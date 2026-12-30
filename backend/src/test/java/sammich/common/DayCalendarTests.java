package sammich.common;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.env.MockEnvironment;

import sammich.TestClock;

import static org.assertj.core.api.Assertions.assertThat;

class DayCalendarTests {

	/** Last second and first second of a day, in winter, in summer and around both clock changes. */
	@ParameterizedTest
	@CsvSource({ "2026-01-15T22:59:59Z, 2026-01-15", "2026-01-15T23:00:00Z, 2026-01-16",
			"2026-07-15T21:59:59Z, 2026-07-15", "2026-07-15T22:00:00Z, 2026-07-16",
			"2026-03-28T22:59:59Z, 2026-03-28", "2026-03-28T23:00:00Z, 2026-03-29",
			"2026-03-29T21:59:59Z, 2026-03-29", "2026-03-29T22:00:00Z, 2026-03-30",
			"2026-10-24T21:59:59Z, 2026-10-24", "2026-10-24T22:00:00Z, 2026-10-25",
			"2026-10-25T22:59:59Z, 2026-10-25", "2026-10-25T23:00:00Z, 2026-10-26" })
	void changesDayAtMidnightInBerlin(String instant, LocalDate expected) {
		TestClock clock = new TestClock();
		clock.set(instant);
		DayCalendar calendar = new DayCalendar(new MockEnvironment(), clock);

		assertThat(calendar.today()).isEqualTo(expected);
		assertThat(calendar.dayOf(Instant.parse(instant))).isEqualTo(expected);
	}

	@Test
	void usesBerlinByDefaultAndTheConfiguredTimezoneOtherwise() {
		Instant instant = Instant.parse("2026-01-15T03:00:00Z");
		DayCalendar standard = new DayCalendar(new MockEnvironment(), new TestClock());
		DayCalendar newYork = new DayCalendar(
				new MockEnvironment().withProperty("SAMMICH_TIMEZONE", "America/New_York"), new TestClock());

		assertThat(standard.timezone()).isEqualTo("Europe/Berlin");
		assertThat(standard.dayOf(instant)).isEqualTo("2026-01-15");
		assertThat(newYork.timezone()).isEqualTo("America/New_York");
		assertThat(newYork.dayOf(instant)).isEqualTo("2026-01-14");
	}

}
