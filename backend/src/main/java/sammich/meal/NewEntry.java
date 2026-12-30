package sammich.meal;

import java.math.BigDecimal;
import java.util.UUID;

import sammich.product.Basis;

/**
 * Values of an entry before it is stored. Product, basis, amount and the values per 100 are null
 * for estimates.
 */
record NewEntry(UUID productId, String name, Basis basis, BigDecimal amount, Totals per100, Totals totals) {
}
