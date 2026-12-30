package sammich;

import java.util.UUID;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

	private static final String OWNER_PASSWORD_VARIABLE = "SAMMICH_OWNER_PASSWORD";

	/**
	 * Random for tests, with characters that are easily damaged on the way. To log in to the
	 * application of ./mvnw spring-boot:test-run, set the environment variable.
	 */
	static final String OWNER_PASSWORD = System.getenv().getOrDefault(OWNER_PASSWORD_VARIABLE,
			"Grüße \"\\ ${x} 🥪 " + UUID.randomUUID());

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgresContainer() {
		return new PostgreSQLContainer(DockerImageName.parse("postgres:18"));
	}

	/** Satisfies the startup check with the throwaway container's own password. */
	@Bean
	DynamicPropertyRegistrar databasePassword(PostgreSQLContainer postgres) {
		return (registry) -> registry.add(DatabasePasswordCheck.VARIABLE, postgres::getPassword);
	}

	@Bean
	DynamicPropertyRegistrar ownerPasswordProperty() {
		return (registry) -> registry.add(OWNER_PASSWORD_VARIABLE, () -> OWNER_PASSWORD);
	}

}
