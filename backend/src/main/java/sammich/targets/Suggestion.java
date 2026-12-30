package sammich.targets;

import java.math.BigDecimal;
import java.util.List;

/**
 * Calculated targets with everything that led to them.
 *
 * @param saved always false, because a suggestion stores nothing
 * @param assumptions sentences for the user
 */
public record Suggestion(boolean saved, Values targets, Calculation calculation, List<String> assumptions,
		List<TargetWarning> warnings) {

	public record Values(BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat) {
	}

	/** @param adjustmentKcal difference to maintenance that the goal needs, negative for losing weight */
	public record Calculation(String formula, int age, BigDecimal bmi, BigDecimal restingKcal,
			BigDecimal activityFactor, BigDecimal maintenanceKcal, BigDecimal adjustmentKcal) {
	}

}
