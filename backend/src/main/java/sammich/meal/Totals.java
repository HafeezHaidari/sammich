package sammich.meal;

import java.math.BigDecimal;

/** Four values that belong together: the exact sums of a day, or its targets, which can be null. */
record Totals(BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat) {
}
