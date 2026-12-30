package sammich;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Starts the real application without a database, because it must stop before connecting. */
@ExtendWith(OutputCaptureExtension.class)
class DatabasePasswordCheckTests {

	@Test
	void missingPasswordStopsStartup(CapturedOutput output) {
		assertStartupFails(Map.of(), output);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "   " })
	void blankPasswordStopsStartup(String password, CapturedOutput output) {
		assertStartupFails(Map.of("SAMMICH_DB_PASSWORD", password), output);
	}

	private static void assertStartupFails(Map<String, Object> variables, CapturedOutput output) {
		// Replaces the real environment variables, so the developer's shell cannot influence the test.
		StandardEnvironment environment = new StandardEnvironment();
		environment.getPropertySources()
			.replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, new MapPropertySource(
					StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, variables));
		SpringApplication application = new SpringApplication(SammichApplication.class);
		application.setEnvironment(environment);

		assertThatThrownBy(() -> application.run("--server.port=0", "--management.server.port=0"))
			.hasRootCauseInstanceOf(MissingDatabasePasswordException.class)
			.rootCause()
			.hasMessageContaining("SAMMICH_DB_PASSWORD");
		assertThat(output).contains("APPLICATION FAILED TO START")
			.contains("The environment variable SAMMICH_DB_PASSWORD is missing or blank.");
	}

}
