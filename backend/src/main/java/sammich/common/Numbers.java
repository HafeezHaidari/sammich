package sammich.common;

import java.math.BigDecimal;

/** Rules for numbers from clients. */
public final class Numbers {

	private static final int MAX_DIGITS_BEFORE_POINT = 10;

	/** Clients send a third as 0.3333333333333333. */
	private static final int MAX_DIGITS_AFTER_POINT = 20;

	public static final String TOO_MANY_DIGITS = "must have at most " + MAX_DIGITS_BEFORE_POINT + " digits before and "
			+ MAX_DIGITS_AFTER_POINT + " after the decimal point";

	private Numbers() {
	}

	/**
	 * Must be checked before any arithmetic: a short text such as 1e1000000000 is a valid
	 * BigDecimal, but calculating with it can exhaust the memory. This check itself does not expand it.
	 */
	public static boolean hasAllowedDigits(BigDecimal value) {
		long digitsBeforePoint = (long) value.precision() - value.scale();
		return digitsBeforePoint <= MAX_DIGITS_BEFORE_POINT && value.scale() <= MAX_DIGITS_AFTER_POINT;
	}

}
