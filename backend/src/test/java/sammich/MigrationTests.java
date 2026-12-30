package sammich;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Updates a database that already has data, like an installation. */
class MigrationTests {

	private static final String CONTENT = """
			SELECT concat((SELECT string_agg(access_token::text, ';') FROM access_token),
			    (SELECT string_agg(meal_log::text, ';') FROM meal_log),
			    (SELECT string_agg(meal_entry::text, ';') FROM meal_entry),
			    (SELECT string_agg(targets::text, ';') FROM targets))""";

	@Test
	void version2KeepsDataOfVersion1() throws Exception {
		try (PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:18"))) {
			postgres.start();
			migrate(postgres, "1");
			try (Connection connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(),
					postgres.getPassword()); Statement statement = connection.createStatement()) {
				statement.execute("""
						INSERT INTO access_token (id, kind, label, token_hash, created_at)
						VALUES (gen_random_uuid(), 'CLAUDE', 'Example', repeat('a', 64), now());
						INSERT INTO meal_log (id, request_hash, access_token_id, created_at)
						SELECT gen_random_uuid(), repeat('b', 64), id, now() FROM access_token;
						INSERT INTO meal_entry (id, meal_log_id, name, estimated, kcal, protein, carbs, fat, eaten_at,
						    local_date, created_at, updated_at)
						SELECT gen_random_uuid(), id, 'Example Estimate', true, 105, 1.3, 27, 0.4, now(), '2026-12-29', now(),
						    now() FROM meal_log;
						INSERT INTO targets VALUES ('2026-12-29', 2200, null, null, null)""");
				String before = content(statement);

				migrate(postgres, "2");

				assertThat(content(statement)).isEqualTo(before).contains("Example Estimate");
				try (ResultSet apps = statement.executeQuery("SELECT count(*) FROM oauth_app")) {
					apps.next();
					assertThat(apps.getInt(1)).isZero();
				}
			}
		}
	}

	@Test
	void version3RenamesOnlyTheKindOfTokensForAiApps() throws Exception {
		try (PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:18"))) {
			postgres.start();
			migrate(postgres, "2");
			try (Connection connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(),
					postgres.getPassword()); Statement statement = connection.createStatement()) {
				// The labels contain the old name too, and must keep it.
				statement.execute("""
						INSERT INTO access_token
						    (id, kind, label, token_hash, created_at, last_used_at, expires_at, revoked_at)
						VALUES
						    (gen_random_uuid(), 'CLAUDE', 'CLAUDE valid', repeat('a', 64), now(), now(), null, null),
						    (gen_random_uuid(), 'CLAUDE', 'CLAUDE revoked', repeat('b', 64), now(), null, null, now()),
						    (gen_random_uuid(), 'CLAUDE', 'CLAUDE expired', repeat('c', 64), now() - interval '2 days',
						        null, now() - interval '1 day', null),
						    (gen_random_uuid(), 'SHORTCUT', 'Example', repeat('d', 64), now(), null, null, null),
						    (gen_random_uuid(), 'WIDGET', 'Example', repeat('e', 64), now(), null, null, now()),
						    (gen_random_uuid(), 'SESSION', 'Dashboard', repeat('f', 64), now(), null, now(), null);
						INSERT INTO product (id, name, basis, kcal, protein, carbs, fat, created_at, updated_at)
						VALUES (gen_random_uuid(), 'CLAUDE', 'G', 63, 11, 4, 0.2, now(), now());
						INSERT INTO meal_log (id, request_hash, access_token_id, created_at)
						SELECT gen_random_uuid(), repeat('b', 64), id, now() FROM access_token;
						INSERT INTO meal_entry (id, meal_log_id, name, estimated, kcal, protein, carbs, fat, eaten_at,
						    local_date, created_at, updated_at)
						SELECT gen_random_uuid(), id, 'CLAUDE', true, 105, 1.3, 27, 0.4, now(), '2026-12-29', now(), now()
						FROM meal_log;
						INSERT INTO targets VALUES ('2026-12-29', 2200, null, null, null);
						INSERT INTO oauth_app (id, name, redirect_uris, created_at)
						VALUES (gen_random_uuid(), 'CLAUDE', '{https://app.example.org/callback}', now());
						INSERT INTO oauth_request (id, app_id, redirect_uri, state, code_challenge, resource, created_at,
						    expires_at)
						SELECT gen_random_uuid(), id, 'https://app.example.org/callback', 'CLAUDE', 'example',
						    'https://sammich.example.com/mcp', now(), now() FROM oauth_app;
						INSERT INTO oauth_code (code_hash, app_id, redirect_uri, code_challenge, resource, expires_at,
						    access_token_id)
						SELECT repeat('a', 64), app.id, 'https://app.example.org/callback', 'example',
						    'https://sammich.example.com/mcp', now(), token.id
						FROM oauth_app app, access_token token WHERE token.label = 'CLAUDE valid'""");
				Map<String, List<String>> before = rows(statement);
				assertThat(before).hasSize(8);
				assertThat(before.values()).noneMatch(List::isEmpty);

				migrate(postgres, "3");

				Map<String, List<String>> expected = new TreeMap<>(before);
				expected.computeIfPresent("access_token",
						(table, tokens) -> tokens.stream()
							.map((token) -> token.replace("\"kind\": \"CLAUDE\"", "\"kind\": \"ASSISTANT\""))
							.toList());
				assertThat(rows(statement)).isEqualTo(expected);
				assertThat(query(statement, "SELECT label FROM access_token WHERE kind = 'ASSISTANT' ORDER BY token_hash"))
					.containsExactly("CLAUDE valid", "CLAUDE revoked", "CLAUDE expired");
				assertThatThrownBy(() -> statement.execute("UPDATE access_token SET kind = 'CLAUDE'"))
					.hasMessageContaining("access_token_kind_valid");
			}
		}
	}

	/** Every row of every table as JSON, by the name of the table. */
	private static Map<String, List<String>> rows(Statement statement) throws Exception {
		Map<String, List<String>> rows = new TreeMap<>();
		for (String table : query(statement, """
				SELECT table_name FROM information_schema.tables
				WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'""")) {
			rows.put(table, query(statement, "SELECT to_jsonb(t)::text FROM " + table + " t ORDER BY 1"));
		}
		return rows;
	}

	private static List<String> query(Statement statement, String sql) throws Exception {
		try (ResultSet result = statement.executeQuery(sql)) {
			List<String> values = new ArrayList<>();
			while (result.next()) {
				values.add(result.getString(1));
			}
			return values;
		}
	}

	private static String content(Statement statement) throws Exception {
		try (ResultSet result = statement.executeQuery(CONTENT)) {
			result.next();
			return result.getString(1);
		}
	}

	private static void migrate(PostgreSQLContainer postgres, String version) {
		Flyway.configure()
			.dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
			.target(version)
			.load()
			.migrate();
	}

}
