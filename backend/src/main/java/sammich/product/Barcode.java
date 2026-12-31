package sammich.product;

/** The number under a barcode, as defined by GS1: 8, 12, 13 or 14 digits, and the last one checks the others. */
final class Barcode {

	private Barcode() {
	}

	/** Removes spaces and hyphens. Returns null if the rest is not a valid barcode. */
	static String normalize(String text) {
		if (text == null) {
			return null;
		}
		String digits = text.replace(" ", "").replace("-", "");
		return switch (digits.length()) {
			case 8, 12, 13, 14 -> hasRightCheckDigit(digits) ? digits : null;
			default -> null;
		};
	}

	/** From the right, the digits count once and three times in turn. */
	private static boolean hasRightCheckDigit(String digits) {
		int sum = 0;
		int weight = 1;
		for (int i = digits.length() - 1; i >= 0; i--) {
			char c = digits.charAt(i);
			// Character.isDigit would also accept digits of other scripts.
			if (c < '0' || c > '9') {
				return false;
			}
			sum += weight * (c - '0');
			weight = 4 - weight;
		}
		return sum % 10 == 0;
	}

}
