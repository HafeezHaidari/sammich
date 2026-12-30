package sammich.meal;

import java.math.BigDecimal;
import java.util.UUID;

import sammich.product.Basis;

/**
 * What an entry consists of, with exact totals. Product, basis, amount and the values per 100 are
 * null for estimates.
 */
record EntryValues(UUID productId, String name, Basis basis, BigDecimal amount, Totals per100, Totals totals) {
}
