package sammich.product;

import java.math.BigDecimal;

/** Nutrition values per 100 g or 100 ml. Fibre and polyols are null if unknown. */
public record Nutrients(BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat, BigDecimal fibre,
		BigDecimal polyols) {
}
