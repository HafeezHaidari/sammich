package sammich.meal;

import java.time.Instant;
import java.time.LocalDate;

/**
 * @param updatedAt when this summary was calculated, in whole seconds
 * @param targetsSet whether at least one target applies to the day
 */
public record DaySummary(LocalDate date, String timezone, Instant updatedAt, Progress kcal, Progress protein,
		Progress carbs, Progress fat, boolean targetsSet, int entryCount, int estimatedCount) {
}
