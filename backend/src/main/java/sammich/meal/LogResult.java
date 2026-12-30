package sammich.meal;

import java.util.List;
import java.util.UUID;

/** Outcome of logging a meal. */
public sealed interface LogResult {

	/**
	 * @param replayed true if the key was already used for this meal, so nothing new was stored
	 * @param possibleDuplicateOf a recent log call with the same content, or null
	 * @param entries for a replay, the original entries that still exist
	 */
	record Logged(UUID mealLogId, boolean replayed, UUID possibleDuplicateOf, List<Entry> entries,
			DaySummary day) implements LogResult {
	}

	/** Nothing was stored, because the key was already used for different content. */
	record KeyConflict() implements LogResult {
	}

}
