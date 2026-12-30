package sammich.meal;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** The only place that rounds and compares consumption, see "Calculation rules" in docs/ARCHITECTURE.md. */
final class DayRules {

	private static final BigDecimal HUNDRED = new BigDecimal("100");

	private DayRules() {
	}

	/** Rounds energy for output, of an entry or a day. */
	static BigDecimal kcal(BigDecimal value) {
		return value.setScale(0, RoundingMode.HALF_UP);
	}

	/** Rounds protein, carbs or fat for output, of an entry or a day. */
	static BigDecimal macro(BigDecimal value) {
		return value.setScale(1, RoundingMode.HALF_UP);
	}

	/**
	 * @param consumed already rounded with {@link #kcal} or {@link #macro}
	 * @param target greater than 0, or null if not set
	 */
	static Progress progress(BigDecimal consumed, BigDecimal target) {
		if (target == null) {
			return new Progress(consumed, null, null, null);
		}
		return new Progress(consumed, target, target.subtract(consumed),
				consumed.multiply(HUNDRED).divide(target, 0, RoundingMode.HALF_UP));
	}

}
