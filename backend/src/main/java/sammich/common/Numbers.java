package sammich.common;

import java.math.BigDecimal;

/** Rules for numbers from clients. */
public final class Numbers {

	private static final int MAX_DIGITS = 10;

	public static final String TOO_MANY_DIGITS = "must have at most " + MAX_DIGITS + " digits before and " + MAX_DIGITS
			+ " after the decimal point";

	private Numbers() {
	}

	/**
	 * Must be checked before any arithmetic: a short text such as 1e1000000000 is a valid
	 * BigDecimal, but calculating with it can exhaust the memory. This check itself does not expand it.
	 */
	public static boolean hasAllowedDigits(BigDecimal value) {
		long digitsBeforePoint = (long) value.precision() - value.scale();
		return digitsBeforePoint <= MAX_DIGITS && value.scale() <= MAX_DIGITS;
	}

}
