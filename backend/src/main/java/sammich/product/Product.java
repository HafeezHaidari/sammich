package sammich.product;

import java.math.BigDecimal;
import java.util.UUID;

/** A stored product. Brand and serving size are null if unknown. */
public record Product(UUID id, String name, String brand, Basis basis, Nutrients per100, BigDecimal servingSize) {
}
