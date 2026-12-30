package sammich.meal;

import java.time.Instant;
import java.time.LocalDate;

/** @param updatedAt when this summary was calculated, in whole seconds */
public record DaySummary(LocalDate date, String timezone, Instant updatedAt, Progress kcal, Progress protein,
		Progress carbs, Progress fat, int entryCount, int estimatedCount) {
}
