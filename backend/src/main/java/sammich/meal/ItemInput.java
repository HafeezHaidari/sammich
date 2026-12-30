package sammich.meal;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Unchecked item of a meal as sent by a client: a product with an amount, or an estimate.
 *
 * @param unit null for {@link Unit#BASE}
 */
public record ItemInput(UUID productId, BigDecimal amount, Unit unit, EstimateInput estimate) {
}
