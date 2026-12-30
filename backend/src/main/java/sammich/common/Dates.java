package sammich.common;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/** Rules for dates from clients. */
public final class Dates {

	/** The first day that can be read, so nothing may be logged before it. */
	public static final LocalDate MIN = LocalDate.of(2000, 1, 1);

	private static final LocalDate MAX = LocalDate.of(2099, 12, 31);

	private Dates() {
	}

	/** Returns null if the text is missing or not a date. Only the second is an error here. */
	public static LocalDate parse(String field, String text, List<InvalidField> errors) {
		if (text == null) {
			return null;
		}
		try {
			return LocalDate.parse(text);
		}
		catch (DateTimeParseException ex) {
			errors.add(new InvalidField(field, "must be a valid date in the format 2026-12-29"));
			return null;
		}
	}

	/** Reports a missing date and one outside of the supported range. */
	public static void check(String field, LocalDate date, List<InvalidField> errors) {
		if (date == null) {
			errors.add(new InvalidField(field, "is required"));
		}
		else if (date.isBefore(MIN) || date.isAfter(MAX)) {
			errors.add(new InvalidField(field, "must be between " + MIN + " and " + MAX));
		}
	}

}
