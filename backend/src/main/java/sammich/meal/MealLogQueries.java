package sammich.meal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Stores and finds log calls. Entries are read through {@link DayQueries}. */
@Component
class MealLogQueries {

	private final JdbcClient jdbcClient;

	MealLogQueries(JdbcClient jdbcClient) {
		this.jdbcClient = jdbcClient;
	}

	record StoredLog(UUID id, String requestHash, Instant createdAt) {
	}

	/**
	 * Returns false if the key is already used. If another transaction has just inserted the same
	 * key, PostgreSQL waits for its end: after a commit the result is false, after a rollback the
	 * row is stored.
	 */
	boolean insertLog(UUID id, String key, String requestHash, UUID accessTokenId, Instant createdAt) {
		return this.jdbcClient.sql("""
				INSERT INTO meal_log (id, idempotency_key, request_hash, access_token_id, created_at)
				VALUES (:id, :key, :requestHash, :accessTokenId, :createdAt)
				ON CONFLICT (idempotency_key) DO NOTHING""")
			.param("id", id)
			.param("key", key)
			.param("requestHash", requestHash)
			.param("accessTokenId", accessTokenId)
			.param("createdAt", timestamp(createdAt))
			.update() == 1;
	}

	StoredLog findByKey(String key) {
		return this.jdbcClient.sql("SELECT id, request_hash, created_at FROM meal_log WHERE idempotency_key = :key")
			.param("key", key)
			.query((row, rowNumber) -> new StoredLog(row.getObject("id", UUID.class), row.getString("request_hash"),
					row.getObject("created_at", OffsetDateTime.class).toInstant()))
			.single();
	}

	/** Returns the newest other log call with the same content that still has entries. */
	Optional<UUID> findDuplicate(UUID id, String requestHash, Instant since) {
		return this.jdbcClient.sql("""
				SELECT l.id FROM meal_log l
				WHERE l.request_hash = :requestHash AND l.created_at >= :since AND l.id <> :id
				  AND EXISTS (SELECT 1 FROM meal_entry e WHERE e.meal_log_id = l.id)
				ORDER BY l.created_at DESC, l.id DESC
				LIMIT 1""")
			.param("requestHash", requestHash)
			.param("since", timestamp(since))
			.param("id", id)
			.query(UUID.class)
			.optional();
	}

	void insertEntry(UUID mealLogId, EntryValues entry, Instant eatenAt, LocalDate localDate, Instant createdAt) {
		Totals per100 = (entry.per100() != null) ? entry.per100() : new Totals(null, null, null, null);
		this.jdbcClient.sql("""
				INSERT INTO meal_entry (id, meal_log_id, product_id, name, estimated, basis, amount, kcal_per_100,
				    protein_per_100, carbs_per_100, fat_per_100, kcal, protein, carbs, fat, eaten_at, local_date,
				    created_at, updated_at)
				VALUES (:id, :mealLogId, :productId, :name, :estimated, :basis, :amount, :kcalPer100,
				    :proteinPer100, :carbsPer100, :fatPer100, :kcal, :protein, :carbs, :fat, :eatenAt, :localDate,
				    :createdAt, :createdAt)""")
			.param("id", UUID.randomUUID())
			.param("mealLogId", mealLogId)
			.param("productId", entry.productId())
			.param("name", entry.name())
			.param("estimated", entry.productId() == null)
			.param("basis", (entry.basis() != null) ? entry.basis().name() : null)
			.param("amount", entry.amount())
			.param("kcalPer100", per100.kcal())
			.param("proteinPer100", per100.protein())
			.param("carbsPer100", per100.carbs())
			.param("fatPer100", per100.fat())
			.param("kcal", entry.totals().kcal())
			.param("protein", entry.totals().protein())
			.param("carbs", entry.totals().carbs())
			.param("fat", entry.totals().fat())
			.param("eatenAt", timestamp(eatenAt))
			.param("localDate", localDate)
			.param("createdAt", timestamp(createdAt))
			.update();
	}

	static OffsetDateTime timestamp(Instant instant) {
		return instant.atOffset(ZoneOffset.UTC);
	}

}
