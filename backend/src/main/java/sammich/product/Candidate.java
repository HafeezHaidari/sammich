package sammich.product;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** A product with its newest entry. The last two values are null if it was never logged. */
public record Candidate(UUID id, String name, String brand, Basis basis, Nutrients per100, BigDecimal servingSize,
		Instant lastLoggedAt, BigDecimal lastAmount) {
}
