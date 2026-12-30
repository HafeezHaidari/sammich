package sammich.targets;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Daily targets. A value is null if that target is not set.
 *
 * @param effectiveFrom first day they apply to, or null if targets were never set
 */
public record Targets(LocalDate effectiveFrom, BigDecimal kcal, BigDecimal protein, BigDecimal carbs,
		BigDecimal fat) {

	static final Targets NONE = new Targets(null, null, null, null, null);

}
