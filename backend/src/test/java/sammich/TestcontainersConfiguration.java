package sammich;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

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

}
