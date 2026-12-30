package sammich.targets;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Service;

import sammich.common.Dates;
import sammich.common.DayCalendar;
import sammich.common.InvalidField;
import sammich.common.NotFoundException;
import sammich.common.ValidationException;

/** All rules for targets. Used by REST and the MCP tools. */
@Service
public class TargetService {

	private static final int MAX_HISTORY = 100;

	private final JdbcClient jdbcClient;

	private final DayCalendar calendar;

	TargetService(JdbcClient jdbcClient, DayCalendar calendar) {
		this.jdbcClient = jdbcClient;
		this.calendar = calendar;
	}

	/** Returns every error of the input. Replacing checks again, so calling this first is optional. */
	public List<InvalidField> validate(TargetsInput input) {
		return TargetRules.apply(input, this.calendar.today()).errors();
	}

	/** Like {@link #validate}, but for {@link #change}, which needs at least one value. */
	public List<InvalidField> validateChange(TargetsInput input) {
		List<InvalidField> errors = new ArrayList<>();
		if (input.kcal() == null && input.protein() == null && input.carbs() == null && input.fat() == null) {
			errors.add(new InvalidField(null, "At least one of kcal, protein, carbs and fat must be set"));
		}
		errors.addAll(validate(input));
		return errors;
	}

	/** Returns the targets that apply today. All values are null if there are none. */
	public Targets current() {
		return this.jdbcClient.sql("""
				SELECT effective_from, kcal, protein, carbs, fat FROM targets
				WHERE effective_from <= :today
				ORDER BY effective_from DESC
				LIMIT 1""")
			.param("today", this.calendar.today())
			.query(TargetService::toTargets)
			.optional()
			.orElse(Targets.NONE);
	}

	/** Returns current, upcoming and past targets. One query, so that they always fit together. */
	public TargetHistory history() {
		LocalDate today = this.calendar.today();
		List<Targets> all = this.jdbcClient.sql("""
				(SELECT effective_from, kcal, protein, carbs, fat FROM targets
				 WHERE effective_from > :today)
				UNION ALL
				(SELECT effective_from, kcal, protein, carbs, fat FROM targets
				 WHERE effective_from <= :today
				 ORDER BY effective_from DESC
				 LIMIT :limit)
				ORDER BY effective_from DESC""")
			.param("today", today)
			.param("limit", MAX_HISTORY)
			.query(TargetService::toTargets)
			.list();
		List<Targets> upcoming = all.stream().filter((targets) -> targets.effectiveFrom().isAfter(today)).toList();
		List<Targets> history = all.subList(upcoming.size(), all.size());
		return new TargetHistory(history.isEmpty() ? null : history.getFirst(), upcoming.reversed(), history);
	}

	/** Replaces all four targets from a day on. One statement, so simultaneous calls cannot conflict. */
	public SavedTargets replace(TargetsInput input) {
		TargetRules.Result result = TargetRules.apply(input, this.calendar.today());
		throwIfInvalid(result.errors());
		return saved(this.jdbcClient.sql("""
				INSERT INTO targets (effective_from, kcal, protein, carbs, fat)
				VALUES (:effectiveFrom, :kcal, :protein, :carbs, :fat)
				ON CONFLICT (effective_from) DO UPDATE
				SET kcal = excluded.kcal, protein = excluded.protein, carbs = excluded.carbs, fat = excluded.fat
				RETURNING effective_from, kcal, protein, carbs, fat"""), result.rounded());
	}

	/**
	 * Changes the given targets from a day on. The others keep the values that apply on that day,
	 * also if those started earlier. If another call has just written the row of that day, PostgreSQL
	 * waits for it and then updates its values, so simultaneous changes of different targets both
	 * take effect.
	 */
	public SavedTargets change(TargetsInput input) {
		throwIfInvalid(validateChange(input));
		TargetRules.Result result = TargetRules.apply(input, this.calendar.today());
		// Midnight may have passed since the check above.
		throwIfInvalid(result.errors());
		return saved(this.jdbcClient.sql("""
				WITH given AS (
				    SELECT CAST(:kcal AS numeric) AS kcal, CAST(:protein AS numeric) AS protein,
				           CAST(:carbs AS numeric) AS carbs, CAST(:fat AS numeric) AS fat
				), latest AS (
				    SELECT kcal, protein, carbs, fat FROM targets
				    WHERE effective_from <= :effectiveFrom
				    ORDER BY effective_from DESC
				    LIMIT 1
				)
				INSERT INTO targets (effective_from, kcal, protein, carbs, fat)
				SELECT :effectiveFrom, coalesce(given.kcal, latest.kcal), coalesce(given.protein, latest.protein),
				       coalesce(given.carbs, latest.carbs), coalesce(given.fat, latest.fat)
				FROM given LEFT JOIN latest ON true
				ON CONFLICT (effective_from) DO UPDATE
				SET kcal = coalesce(:kcal, targets.kcal), protein = coalesce(:protein, targets.protein),
				    carbs = coalesce(:carbs, targets.carbs), fat = coalesce(:fat, targets.fat)
				RETURNING effective_from, kcal, protein, carbs, fat"""), result.rounded());
	}

	/** Removes targets that have not started yet. The others already count for a day. */
	public void deleteUpcoming(LocalDate effectiveFrom) {
		List<InvalidField> errors = new ArrayList<>();
		Dates.check("date", effectiveFrom, errors);
		throwIfInvalid(errors);
		int deleted = this.jdbcClient
			.sql("DELETE FROM targets WHERE effective_from = :effectiveFrom AND effective_from > :today")
			.param("effectiveFrom", effectiveFrom)
			.param("today", this.calendar.today())
			.update();
		if (deleted == 0) {
			throw new NotFoundException("No upcoming targets start on this date.");
		}
	}

	/** Runs a statement that stores the values and returns the resulting row. */
	private static SavedTargets saved(StatementSpec statement, Targets values) {
		Targets stored = statement.param("effectiveFrom", values.effectiveFrom())
			.param("kcal", values.kcal())
			.param("protein", values.protein())
			.param("carbs", values.carbs())
			.param("fat", values.fat())
			.query(TargetService::toTargets)
			.single();
		return new SavedTargets(stored, TargetRules.warnings(stored));
	}

	private static void throwIfInvalid(List<InvalidField> errors) {
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
	}

	private static Targets toTargets(ResultSet row, int rowNumber) throws SQLException {
		return new Targets(row.getObject("effective_from", LocalDate.class), row.getBigDecimal("kcal"),
				row.getBigDecimal("protein"), row.getBigDecimal("carbs"), row.getBigDecimal("fat"));
	}

}
