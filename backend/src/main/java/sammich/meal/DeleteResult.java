package sammich.meal;

/**
 * @param deleted the entry as it was before
 * @param day summary of its day without it
 */
public record DeleteResult(Entry deleted, DaySummary day) {
}
