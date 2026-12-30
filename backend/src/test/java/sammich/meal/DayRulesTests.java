package sammich.meal;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class DayRulesTests {

	@ParameterizedTest
	@CsvSource({ "0, 0", "0.49, 0", "0.50, 1", "157.49, 157", "157.50, 158", "158.50, 159" })
	void roundsKcalToWholeNumbers(BigDecimal value, BigDecimal expected) {
		assertThat(DayRules.kcal(value)).isEqualByComparingTo(expected);
	}

	@ParameterizedTest
	@CsvSource({ "0, 0", "0.04, 0", "0.05, 0.1", "98.44, 98.4", "98.45, 98.5", "98.55, 98.6", "99.95, 100" })
	void roundsMacrosToOneDecimal(BigDecimal value, BigDecimal expected) {
		assertThat(DayRules.macro(value)).isEqualByComparingTo(expected);
	}

	@ParameterizedTest
	@CsvSource({ "1450, 2200, 750, 66", "98.5, 150, 51.5, 66", "2200, 2200, 0, 100",
			// Above the target
			"2500, 2000, -500, 125", "70.1, 70, -0.1, 100",
			// Percent at .5
			"1, 200, 199, 1", "0.9, 200, 199.1, 0",
			// Smallest and fractional targets
			"100, 0.1, -99.9, 100000", "1450, 2200.5, 750.5, 66",
			// A day without entries
			"0, 2200, 2200, 0" })
	void comparesWithTarget(BigDecimal consumed, BigDecimal target, BigDecimal remaining, BigDecimal percent) {
		Progress progress = DayRules.progress(consumed, target);

		assertThat(progress.consumed()).isEqualByComparingTo(consumed);
		assertThat(progress.target()).isEqualByComparingTo(target);
		assertThat(progress.remaining()).isEqualByComparingTo(remaining);
		assertThat(progress.percent()).isEqualByComparingTo(percent);
	}

	@Test
	void leavesOutComparisonWithoutTarget() {
		BigDecimal consumed = new BigDecimal("160");

		assertThat(DayRules.progress(consumed, null)).isEqualTo(new Progress(consumed, null, null, null));
	}

}
