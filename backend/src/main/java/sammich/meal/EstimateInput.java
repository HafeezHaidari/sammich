package sammich.meal;

import java.math.BigDecimal;

/** Unchecked description and totals of something without a product, as sent by a client. */
public record EstimateInput(String description, BigDecimal kcal, BigDecimal protein, BigDecimal carbs,
		BigDecimal fat) {
}
