package sammich.targets;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import sammich.common.DayCalendar;
import sammich.common.InvalidField;
import sammich.common.ValidationException;

/** All rules for targets. Used by REST and the MCP tools. */
@Service
public class TargetService {

	private final JdbcClient jdbcClient;

	private final DayCalendar calendar;

	TargetService(JdbcClient jdbcClient, DayCalendar calendar) {
		this.jdbcClient = jdbcClient;
		this.calendar = calendar;
	}

	/** Returns every error of the input. Replacing checks again, so calling this first is optional. */
	public List<InvalidField> validate(TargetsInput input) {
		return TargetRules.apply(input).errors();
	}

	/** Like {@link #validate}, but for {@link #change}, which needs at least one value. */
	public List<InvalidField> validateChange(TargetsInput input) {
		if (input.kcal() == null && input.protein() == null && input.carbs() == null && input.fat() == null) {
			return List.of(new InvalidField(null, "At least one of kcal, protein, carbs and fat must be set"));
		}
		return validate(input);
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

	/** Replaces all four targets from today on. One statement, so simultaneous calls cannot conflict. */
	public Targets replace(TargetsInput input) {
		TargetRules.Result result = TargetRules.apply(input);
		if (!result.errors().isEmpty()) {
			throw new ValidationException(result.errors());
		}
		return this.jdbcClient.sql("""
				INSERT INTO targets (effective_from, kcal, protein, carbs, fat)
				VALUES (:today, :kcal, :protein, :carbs, :fat)
				ON CONFLICT (effective_from) DO UPDATE
				SET kcal = excluded.kcal, protein = excluded.protein, carbs = excluded.carbs, fat = excluded.fat
				RETURNING effective_from, kcal, protein, carbs, fat""")
			.param("today", this.calendar.today())
			.param("kcal", result.rounded().kcal())
			.param("protein", result.rounded().protein())
			.param("carbs", result.rounded().carbs())
			.param("fat", result.rounded().fat())
			.query(TargetService::toTargets)
			.single();
	}

	/**
	 * Changes the given targets from today on. The others keep the values that apply today, also if
	 * those started earlier. If another call has just written the row of today, PostgreSQL waits for
	 * it and then updates its values, so simultaneous changes of different targets both take effect.
	 */
	public Targets change(TargetsInput input) {
		List<InvalidField> errors = validateChange(input);
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
		TargetsInput rounded = TargetRules.apply(input).rounded();
		return this.jdbcClient.sql("""
				WITH given AS (
				    SELECT CAST(:kcal AS numeric) AS kcal, CAST(:protein AS numeric) AS protein,
				           CAST(:carbs AS numeric) AS carbs, CAST(:fat AS numeric) AS fat
				), latest AS (
				    SELECT kcal, protein, carbs, fat FROM targets
				    WHERE effective_from <= :today
				    ORDER BY effective_from DESC
				    LIMIT 1
				)
				INSERT INTO targets (effective_from, kcal, protein, carbs, fat)
				SELECT :today, coalesce(given.kcal, latest.kcal), coalesce(given.protein, latest.protein),
				       coalesce(given.carbs, latest.carbs), coalesce(given.fat, latest.fat)
				FROM given LEFT JOIN latest ON true
				ON CONFLICT (effective_from) DO UPDATE
				SET kcal = coalesce(:kcal, targets.kcal), protein = coalesce(:protein, targets.protein),
				    carbs = coalesce(:carbs, targets.carbs), fat = coalesce(:fat, targets.fat)
				RETURNING effective_from, kcal, protein, carbs, fat""")
			.param("today", this.calendar.today())
			.param("kcal", rounded.kcal())
			.param("protein", rounded.protein())
			.param("carbs", rounded.carbs())
			.param("fat", rounded.fat())
			.query(TargetService::toTargets)
			.single();
	}

	private static Targets toTargets(ResultSet row, int rowNumber) throws SQLException {
		return new Targets(row.getObject("effective_from", LocalDate.class), row.getBigDecimal("kcal"),
				row.getBigDecimal("protein"), row.getBigDecimal("carbs"), row.getBigDecimal("fat"));
	}

}
