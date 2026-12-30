package sammich.common;

import java.sql.SQLException;

/** Text about an unexpected exception for the log. */
public final class ExceptionDescription {

	private static final int MAX_CAUSES = 10;

	private ExceptionDescription() {
	}

	/**
	 * Describes an exception without its message, because messages can contain names and values.
	 * Class names, SQL states and stack frames are enough to find the place.
	 */
	public static String of(Throwable throwable) {
		StringBuilder text = new StringBuilder();
		Throwable current = throwable;
		for (int i = 0; current != null && i < MAX_CAUSES; i++) {
			text.append((i == 0) ? "" : "\nCaused by: ").append(current.getClass().getName());
			if (current instanceof SQLException sqlException) {
				text.append(" (SQL state ").append(sqlException.getSQLState()).append(')');
			}
			for (StackTraceElement frame : current.getStackTrace()) {
				text.append("\n\tat ").append(frame);
			}
			current = current.getCause();
		}
		return text.toString();
	}

}
