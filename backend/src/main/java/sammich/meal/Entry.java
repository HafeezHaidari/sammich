package sammich.meal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import sammich.product.Basis;

/**
 * A logged entry with its totals rounded for output. Product, amount and basis are null for
 * estimates.
 */
public record Entry(UUID id, UUID productId, String name, boolean estimated, BigDecimal amount, Basis basis,
		BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat, Instant eatenAt) {
}
