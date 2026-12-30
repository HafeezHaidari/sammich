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

/** All rules for targets. Used by REST, and by the MCP tools later. */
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

	private static Targets toTargets(ResultSet row, int rowNumber) throws SQLException {
		return new Targets(row.getObject("effective_from", LocalDate.class), row.getBigDecimal("kcal"),
				row.getBigDecimal("protein"), row.getBigDecimal("carbs"), row.getBigDecimal("fat"));
	}

}
