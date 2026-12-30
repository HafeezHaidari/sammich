package sammich.targets;

import java.math.BigDecimal;

/** New targets from a client. A null value removes that target. */
public record TargetsInput(BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat) {
}
