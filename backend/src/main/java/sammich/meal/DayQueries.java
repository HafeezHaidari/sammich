package sammich.meal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import sammich.product.Basis;

/** Reads days and their entries. */
@Component
class DayQueries {

	private final JdbcClient jdbcClient;

	DayQueries(JdbcClient jdbcClient) {
		this.jdbcClient = jdbcClient;
	}

	/** Exact sums of a day and the targets that apply to it. */
	record DayTotals(LocalDate date, Totals consumed, Totals targets, int entryCount, int estimatedCount) {
	}

	/** Returns every day of the range, oldest first, with a single query. Both dates are included. */
	List<DayTotals> findTotals(LocalDate from, LocalDate to) {
		// Days are counted as numbers, because a series of timestamps would depend on the session's timezone.
		return this.jdbcClient.sql("""
				SELECT d.day, e.kcal, e.protein, e.carbs, e.fat, e.entry_count, e.estimated_count,
				       t.kcal AS target_kcal, t.protein AS target_protein, t.carbs AS target_carbs,
				       t.fat AS target_fat
				FROM (
				    SELECT CAST(:from AS date) + n AS day
				    FROM generate_series(0, CAST(:to AS date) - CAST(:from AS date)) AS n
				) d
				CROSS JOIN LATERAL (
				    SELECT coalesce(sum(kcal), 0) AS kcal, coalesce(sum(protein), 0) AS protein,
				           coalesce(sum(carbs), 0) AS carbs, coalesce(sum(fat), 0) AS fat,
				           count(*) AS entry_count, count(*) FILTER (WHERE estimated) AS estimated_count
				    FROM meal_entry
				    WHERE local_date = d.day
				) e
				LEFT JOIN LATERAL (
				    SELECT kcal, protein, carbs, fat FROM targets
				    WHERE effective_from <= d.day
				    ORDER BY effective_from DESC
				    LIMIT 1
				) t ON true
				ORDER BY d.day""")
			.param("from", from)
			.param("to", to)
			.query(DayQueries::toTotals)
			.list();
	}

	/** Ordered by the time they were eaten, then logged. The ID only makes the order of equal times stable. */
	List<Entry> findEntries(LocalDate date) {
		return this.jdbcClient.sql("""
				SELECT id, product_id, name, estimated, amount, basis, kcal, protein, carbs, fat, eaten_at
				FROM meal_entry
				WHERE local_date = :date
				ORDER BY eaten_at, created_at, id""")
			.param("date", date)
			.query(DayQueries::toEntry)
			.list();
	}

	/** Entries of one log call that still exist, in the order of the request. */
	List<Entry> findEntriesOfMeal(UUID mealLogId) {
		return this.jdbcClient.sql("""
				SELECT id, product_id, name, estimated, amount, basis, kcal, protein, carbs, fat, eaten_at
				FROM meal_entry
				WHERE meal_log_id = :mealLogId
				ORDER BY created_at, id""")
			.param("mealLogId", mealLogId)
			.query(DayQueries::toEntry)
			.list();
	}

	private static DayTotals toTotals(ResultSet row, int rowNumber) throws SQLException {
		return new DayTotals(row.getObject("day", LocalDate.class),
				new Totals(row.getBigDecimal("kcal"), row.getBigDecimal("protein"), row.getBigDecimal("carbs"),
						row.getBigDecimal("fat")),
				new Totals(row.getBigDecimal("target_kcal"), row.getBigDecimal("target_protein"),
						row.getBigDecimal("target_carbs"), row.getBigDecimal("target_fat")),
				row.getInt("entry_count"), row.getInt("estimated_count"));
	}

	/** Needs the columns that the queries above select. */
	static Entry toEntry(ResultSet row, int rowNumber) throws SQLException {
		String basis = row.getString("basis");
		return new Entry(row.getObject("id", UUID.class), row.getObject("product_id", UUID.class),
				row.getString("name"), row.getBoolean("estimated"), row.getBigDecimal("amount"),
				(basis != null) ? Basis.valueOf(basis) : null, DayRules.kcal(row.getBigDecimal("kcal")),
				DayRules.macro(row.getBigDecimal("protein")), DayRules.macro(row.getBigDecimal("carbs")),
				DayRules.macro(row.getBigDecimal("fat")), row.getObject("eaten_at", OffsetDateTime.class).toInstant());
	}

}
