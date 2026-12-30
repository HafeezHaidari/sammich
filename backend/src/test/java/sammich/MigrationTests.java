package sammich;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;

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
