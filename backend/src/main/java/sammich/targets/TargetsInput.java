package sammich.targets;

import java.math.BigDecimal;

/** New targets from a client. Null removes that target, or keeps it in {@link TargetService#change}. */
public record TargetsInput(BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat) {
}
