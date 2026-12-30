package sammich.common;

/** Rules for text that is stored in or compared with the database. */
public final class Texts {

	private Texts() {
	}

	/**
	 * Removes surrounding whitespace, including non-breaking spaces and other characters that
	 * {@link String#strip()} keeps. Returns null for null.
	 */
	public static String trim(String text) {
		if (text == null) {
			return null;
		}
		int start = 0;
		int end = text.length();
		while (start < end && isSpace(text.charAt(start))) {
			start++;
		}
		while (end > start && isSpace(text.charAt(end - 1))) {
			end--;
		}
		return text.substring(start, end);
	}

	/** Number of characters as PostgreSQL counts them, so an emoji is one. */
	public static int length(String text) {
		return text.codePointCount(0, text.length());
	}

	/** PostgreSQL cannot store the null character or half of a surrogate pair. */
	public static boolean isStorable(String text) {
		return text.codePoints().noneMatch((c) -> c == 0 || Character.getType(c) == Character.SURROGATE);
	}

	private static boolean isSpace(char c) {
		return Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\u0085';
	}

}
