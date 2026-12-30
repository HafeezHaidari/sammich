package sammich;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/** Compares the migrated database with the section "Data model" in docs/ARCHITECTURE.md. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.NONE)
class DatabaseSchemaTests {

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void hasOnlyTheDocumentedTables() {
		List<String> tables = this.jdbcTemplate
			.queryForList("SELECT tablename FROM pg_tables WHERE schemaname = 'public'", String.class);

		assertThat(tables).containsExactlyInAnyOrder("access_token", "product", "meal_log", "meal_entry", "targets",
				"oauth_app", "oauth_request", "oauth_code", "flyway_schema_history");
	}

	@Test
	void accessTokenColumns() {
		assertThat(columnsOf("access_token")).isEqualTo("""
				id uuid
				kind text
				label text
				token_hash text
				created_at timestamp with time zone
				last_used_at timestamp with time zone, null
				expires_at timestamp with time zone, null
				revoked_at timestamp with time zone, null
				""");
	}

	@Test
	void productColumns() {
		assertThat(columnsOf("product")).isEqualTo("""
				id uuid
				name text
				brand text, null
				basis text
				kcal numeric(7,2)
				protein numeric(7,2)
				carbs numeric(7,2)
				fat numeric(7,2)
				fibre numeric(7,2), null
				polyols numeric(7,2), null
				serving_size numeric(8,2), null
				created_at timestamp with time zone
				updated_at timestamp with time zone
				""");
	}

	@Test
	void mealLogColumns() {
		assertThat(columnsOf("meal_log")).isEqualTo("""
				id uuid
				idempotency_key text, null
				request_hash text
				access_token_id uuid, null
				created_at timestamp with time zone
				""");
	}

	@Test
	void mealEntryColumns() {
		assertThat(columnsOf("meal_entry")).isEqualTo("""
				id uuid
				meal_log_id uuid
				product_id uuid, null
				name text
				estimated boolean
				basis text, null
				amount numeric(8,2), null
				kcal_per_100 numeric(7,2), null
				protein_per_100 numeric(7,2), null
				carbs_per_100 numeric(7,2), null
				fat_per_100 numeric(7,2), null
				kcal numeric(9,2)
				protein numeric(9,2)
				carbs numeric(9,2)
				fat numeric(9,2)
				eaten_at timestamp with time zone
				local_date date
				created_at timestamp with time zone
				updated_at timestamp with time zone
				""");
	}

	@Test
	void targetsColumns() {
		assertThat(columnsOf("targets")).isEqualTo("""
				effective_from date
				kcal numeric(7,1), null
				protein numeric(7,1), null
				carbs numeric(7,1), null
				fat numeric(7,1), null
				""");
	}

	@Test
	void oauthColumns() {
		assertThat(columnsOf("oauth_app")).isEqualTo("""
				id uuid
				name text, null
				secret_hash text, null
				redirect_uris text[]
				created_at timestamp with time zone
				connected_at timestamp with time zone, null
				""");
		assertThat(columnsOf("oauth_request")).isEqualTo("""
				id uuid
				app_id uuid
				redirect_uri text
				state text, null
				code_challenge text
				resource text
				created_at timestamp with time zone
				expires_at timestamp with time zone
				""");
		assertThat(columnsOf("oauth_code")).isEqualTo("""
				code_hash text
				app_id uuid
				redirect_uri text
				code_challenge text
				resource text
				expires_at timestamp with time zone
				access_token_id uuid, null
				""");
	}

	@Test
	void appHasUpToTenAddresses() {
		String insert = """
				INSERT INTO oauth_app (id, redirect_uris, created_at)
				VALUES (gen_random_uuid(), array_fill('https://app.example.org/'::text, ARRAY[?]), now())""";

		assertThat(this.jdbcTemplate.update(insert, 10)).isEqualTo(1);
		this.jdbcTemplate.update("DELETE FROM oauth_app");
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> this.jdbcTemplate.update(insert, 11))
			.withMessageContaining("oauth_app_redirect_uris_count");
	}

	@Test
	void noColumnHasADefault() {
		List<String> columns = this.jdbcTemplate.queryForList("""
				SELECT table_name || '.' || column_name FROM information_schema.columns
				WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'
				  AND (column_default IS NOT NULL OR is_identity = 'YES' OR is_generated <> 'NEVER')
				""", String.class);

		assertThat(columns).isEmpty();
	}

	@ParameterizedTest
	@CsvSource(delimiter = ';', textBlock = """
			product_search_idx                    ; gin (lower(((name || ' '::text) || COALESCE(brand, ''::text))) gin_trgm_ops)
			meal_log_request_hash_created_at_idx  ; btree (request_hash, created_at)
			meal_entry_local_date_idx             ; btree (local_date)
			meal_entry_meal_log_id_idx            ; btree (meal_log_id)
			meal_entry_product_id_eaten_at_idx    ; btree (product_id, eaten_at)
			""", quoteCharacter = '"')
	void hasIndex(String name, String definition) {
		String actual = this.jdbcTemplate.queryForObject(
				"SELECT indexdef FROM pg_indexes WHERE schemaname = 'public' AND indexname = ?", String.class, name);

		assertThat(actual).endsWith(" USING " + definition);
	}

	/** One line per column in table order: name, type and ", null" if the column is nullable. */
	private String columnsOf(String table) {
		List<String> columns = this.jdbcTemplate.queryForList("""
				SELECT attname || ' ' || format_type(atttypid, atttypmod) || CASE WHEN attnotnull THEN '' ELSE ', null' END
				FROM pg_attribute
				WHERE attrelid = CAST(? AS regclass) AND attnum > 0 AND NOT attisdropped
				ORDER BY attnum
				""", String.class, table);
		return String.join("\n", columns) + "\n";
	}

}
