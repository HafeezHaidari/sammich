package sammich.targets;

import java.math.BigDecimal;

/**
 * New targets from a client. Null removes that target, or keeps it in {@link TargetService#change}.
 *
 * @param effectiveFrom first day they apply to, in the format 2026-12-29, or null for today
 */
public record TargetsInput(String effectiveFrom, BigDecimal kcal, BigDecimal protein, BigDecimal carbs,
		BigDecimal fat) {
}
