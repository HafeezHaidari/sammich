package sammich.meal;

import java.math.BigDecimal;

/**
 * Four values that belong together: the exact sums of a day, the totals of an entry, its values
 * per 100, or targets, which can be null.
 */
record Totals(BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat) {
}
