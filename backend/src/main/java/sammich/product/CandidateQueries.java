package sammich.product;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Finds products together with their newest entry. Plain SQL, because JPQL has no trigram operators. */
@Component
class CandidateQueries {

	/**
	 * Means 0.45. PostgreSQL calculates the similarity with less precision than the threshold, so
	 * a similarity of exactly 0.45 would not reach a threshold of 0.45.
	 */
	private static final String THRESHOLD = "0.4499999";

	/** Exactly the expression of the index product_search_idx. */
	private static final String SEARCH_TEXT = "lower(p.name || ' ' || coalesce(p.brand, ''))";

	private static final String SELECT = """
			SELECT p.id, p.name, p.brand, p.basis, p.kcal, p.protein, p.carbs, p.fat, p.fibre, p.polyols,
			       p.serving_size, e.eaten_at AS last_logged_at, e.amount AS last_amount
			FROM product p
			LEFT JOIN LATERAL (
			    SELECT eaten_at, amount FROM meal_entry
			    WHERE product_id = p.id
			    ORDER BY eaten_at DESC, created_at DESC, id DESC
			    LIMIT 1
			) e ON true
			""";

	private static final String BY_LAST_LOGGED_AND_NAME = """
			e.eaten_at DESC NULLS LAST, lower(p.name), lower(coalesce(p.brand, '')), p.id
			LIMIT :limit
			""";

	private final JdbcClient jdbcClient;

	CandidateQueries(JdbcClient jdbcClient) {
		this.jdbcClient = jdbcClient;
	}

	@Transactional
	public List<Candidate> search(String query, int limit) {
		// The last argument limits the setting to this transaction, so the pooled connection stays clean.
		this.jdbcClient.sql("SELECT set_config('pg_trgm.word_similarity_threshold', :threshold, true)")
			.param("threshold", THRESHOLD)
			.query(String.class)
			.single();
		String sql = SELECT + "WHERE " + SEARCH_TEXT + " LIKE lower(:pattern) OR lower(:query) <% " + SEARCH_TEXT
				+ " ORDER BY lower(p.name) = lower(:query) DESC, word_similarity(lower(:query), " + SEARCH_TEXT
				+ ") DESC, " + BY_LAST_LOGGED_AND_NAME;
		return this.jdbcClient.sql(sql)
			.param("query", query)
			.param("pattern", "%" + escapeLikePattern(query) + "%")
			.param("limit", limit)
			.query(CandidateQueries::toCandidate)
			.list();
	}

	@Transactional(readOnly = true)
	public List<Candidate> findRecentlyLogged(int limit) {
		return this.jdbcClient.sql(SELECT + "ORDER BY " + BY_LAST_LOGGED_AND_NAME)
			.param("limit", limit)
			.query(CandidateQueries::toCandidate)
			.list();
	}

	/** Compares like the unique index product_name_brand_unique. */
	@Transactional(readOnly = true)
	public List<Candidate> findByNameAndBrand(String name, String brand) {
		return this.jdbcClient
			.sql(SELECT + "WHERE lower(p.name) = lower(:name) AND lower(coalesce(p.brand, '')) = lower(:brand)")
			.param("name", name)
			.param("brand", (brand != null) ? brand : "")
			.query(CandidateQueries::toCandidate)
			.list();
	}

	private static String escapeLikePattern(String text) {
		return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

	private static Candidate toCandidate(ResultSet row, int rowNumber) throws SQLException {
		OffsetDateTime lastLoggedAt = row.getObject("last_logged_at", OffsetDateTime.class);
		return new Candidate(row.getObject("id", UUID.class), row.getString("name"), row.getString("brand"),
				Basis.valueOf(row.getString("basis")),
				new Nutrients(number(row, "kcal"), number(row, "protein"), number(row, "carbs"), number(row, "fat"),
						number(row, "fibre"), number(row, "polyols")),
				number(row, "serving_size"), (lastLoggedAt != null) ? lastLoggedAt.toInstant() : null,
				number(row, "last_amount"));
	}

	private static BigDecimal number(ResultSet row, String column) throws SQLException {
		return row.getBigDecimal(column);
	}

}
