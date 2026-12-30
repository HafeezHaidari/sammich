package sammich.meal;

import java.math.BigDecimal;

/**
 * Unchecked change of an entry as sent by a client. Null fields stay as they are.
 *
 * @param amount only for entries with a product
 * @param unit null for {@link Unit#BASE}, needs an amount
 * @param eatenAt ISO 8601 date and time, with or without offset
 * @param estimate only for estimates, replaces all of their values
 */
public record EntryInput(BigDecimal amount, Unit unit, String eatenAt, EstimateInput estimate) {

	boolean isEmpty() {
		return this.amount == null && this.unit == null && this.eatenAt == null && this.estimate == null;
	}

}
