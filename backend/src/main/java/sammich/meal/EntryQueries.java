package sammich.meal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import sammich.product.Basis;

/** Changes and deletes stored entries. */
@Component
class EntryQueries {

	private final JdbcClient jdbcClient;

	EntryQueries(JdbcClient jdbcClient) {
		this.jdbcClient = jdbcClient;
	}

	/** An entry with exact values, and the day it belongs to. */
	record StoredEntry(EntryValues values, Instant eatenAt, LocalDate localDate) {
	}

	/** An entry for output, and the day it belonged to. */
	record DeletedEntry(Entry entry, LocalDate localDate) {
	}

	/**
	 * Locks the entry until the transaction ends. If another transaction is changing it, PostgreSQL
	 * waits and returns the values that one has written, or nothing if it deleted the entry.
	 */
	Optional<StoredEntry> findAndLock(UUID id) {
		return this.jdbcClient.sql("""
				SELECT product_id, name, basis, amount, kcal_per_100, protein_per_100, carbs_per_100, fat_per_100,
				       kcal, protein, carbs, fat, eaten_at, local_date
				FROM meal_entry
				WHERE id = :id
				FOR UPDATE""")
			.param("id", id)
			.query(EntryQueries::toStoredEntry)
			.optional();
	}

	/** Product, basis and the values per 100 never change, so they are not written. */
	Entry update(UUID id, StoredEntry entry, Instant updatedAt) {
		EntryValues values = entry.values();
		return this.jdbcClient.sql("""
				UPDATE meal_entry
				SET name = :name, amount = :amount, kcal = :kcal, protein = :protein, carbs = :carbs, fat = :fat,
				    eaten_at = :eatenAt, local_date = :localDate, updated_at = :updatedAt
				WHERE id = :id
				RETURNING id, product_id, name, estimated, amount, basis, kcal, protein, carbs, fat, eaten_at""")
			.param("id", id)
			.param("name", values.name())
			.param("amount", values.amount())
			.param("kcal", values.totals().kcal())
			.param("protein", values.totals().protein())
			.param("carbs", values.totals().carbs())
			.param("fat", values.totals().fat())
			.param("eatenAt", MealLogQueries.timestamp(entry.eatenAt()))
			.param("localDate", entry.localDate())
			.param("updatedAt", MealLogQueries.timestamp(updatedAt))
			.query(DayQueries::toEntry)
			.single();
	}

	/** Returns the entry as it was last, or nothing if it does not exist. */
	Optional<DeletedEntry> delete(UUID id) {
		return this.jdbcClient.sql("""
				DELETE FROM meal_entry
				WHERE id = :id
				RETURNING id, product_id, name, estimated, amount, basis, kcal, protein, carbs, fat, eaten_at,
				    local_date""")
			.param("id", id)
			.query((row, rowNumber) -> new DeletedEntry(DayQueries.toEntry(row, rowNumber),
					row.getObject("local_date", LocalDate.class)))
			.optional();
	}

	private static StoredEntry toStoredEntry(ResultSet row, int rowNumber) throws SQLException {
		UUID productId = row.getObject("product_id", UUID.class);
		Totals totals = new Totals(row.getBigDecimal("kcal"), row.getBigDecimal("protein"),
				row.getBigDecimal("carbs"), row.getBigDecimal("fat"));
		EntryValues values = (productId == null)
				? new EntryValues(null, row.getString("name"), null, null, null, totals)
				: new EntryValues(productId, row.getString("name"), Basis.valueOf(row.getString("basis")),
						row.getBigDecimal("amount"),
						new Totals(row.getBigDecimal("kcal_per_100"), row.getBigDecimal("protein_per_100"),
								row.getBigDecimal("carbs_per_100"), row.getBigDecimal("fat_per_100")),
						totals);
		return new StoredEntry(values, row.getObject("eaten_at", OffsetDateTime.class).toInstant(),
				row.getObject("local_date", LocalDate.class));
	}

}
