package sammich.meal;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import sammich.common.DayCalendar;
import sammich.common.InvalidField;
import sammich.common.ValidationException;
import sammich.meal.DayQueries.DayTotals;

/** What was eaten on a day and what is left. Used by REST, and by the MCP tools later. */
@Service
public class DayService {

	/** The first day that can be read, so nothing may be logged before it. */
	static final LocalDate MIN_DATE = LocalDate.of(2000, 1, 1);

	private static final LocalDate MAX_DATE = LocalDate.of(2099, 12, 31);

	private static final int MAX_DAYS = 92;

	private final DayQueries queries;

	private final DayCalendar calendar;

	private final Clock clock;

	DayService(DayQueries queries, DayCalendar calendar, Clock clock) {
		this.queries = queries;
		this.calendar = calendar;
		this.clock = clock;
	}

	public DaySummary today() {
		// Read once, so date and time of the summary fit together at midnight.
		Instant now = this.clock.instant();
		return summary(this.calendar.dayOf(now), now);
	}

	/** Sees changes of the caller's transaction, so it can be called right after writing an entry. */
	public DaySummary summary(LocalDate date) {
		return summary(date, this.clock.instant());
	}

	/** Returns the day with its entries. The isolation level gives both queries the same data. */
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public Day day(LocalDate date) {
		List<InvalidField> errors = new ArrayList<>();
		checkDate("date", date, errors);
		throwIfInvalid(errors);
		return new Day(summary(date), this.queries.findEntries(date));
	}

	/** Returns one summary per day, oldest first. Both dates are included. */
	public List<DaySummary> range(LocalDate from, LocalDate to) {
		List<InvalidField> errors = new ArrayList<>();
		checkDate("from", from, errors);
		checkDate("to", to, errors);
		if (from != null && to != null) {
			if (from.isAfter(to)) {
				errors.add(new InvalidField(null, "from must not be after to"));
			}
			else if (ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) {
				errors.add(new InvalidField(null, "The range must have at most " + MAX_DAYS + " days"));
			}
		}
		throwIfInvalid(errors);
		Instant now = this.clock.instant();
		return this.queries.findTotals(from, to).stream().map((totals) -> toSummary(totals, now)).toList();
	}

	private DaySummary summary(LocalDate date, Instant now) {
		return toSummary(this.queries.findTotals(date, date).getFirst(), now);
	}

	private DaySummary toSummary(DayTotals day, Instant now) {
		Totals consumed = day.consumed();
		Totals targets = day.targets();
		return new DaySummary(day.date(), this.calendar.timezone(), now.truncatedTo(ChronoUnit.SECONDS),
				DayRules.progress(DayRules.kcal(consumed.kcal()), targets.kcal()),
				DayRules.progress(DayRules.macro(consumed.protein()), targets.protein()),
				DayRules.progress(DayRules.macro(consumed.carbs()), targets.carbs()),
				DayRules.progress(DayRules.macro(consumed.fat()), targets.fat()), day.entryCount(),
				day.estimatedCount());
	}

	private static void checkDate(String field, LocalDate date, List<InvalidField> errors) {
		if (date == null) {
			errors.add(new InvalidField(field, "is required"));
		}
		else if (date.isBefore(MIN_DATE) || date.isAfter(MAX_DATE)) {
			errors.add(new InvalidField(field, "must be between " + MIN_DATE + " and " + MAX_DATE));
		}
	}

	private static void throwIfInvalid(List<InvalidField> errors) {
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
	}

}
