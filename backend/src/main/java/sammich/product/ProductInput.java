package sammich.product;

import java.math.BigDecimal;

/**
 * Unchecked values as sent by a client.
 *
 * @param valuesPer the amount in g or ml the nutrition values refer to, null for 100
 */
public record ProductInput(String name, String brand, Basis basis, BigDecimal kcal, BigDecimal protein,
		BigDecimal carbs, BigDecimal fat, BigDecimal fibre, BigDecimal polyols, BigDecimal valuesPer,
		BigDecimal servingSize) {
}
