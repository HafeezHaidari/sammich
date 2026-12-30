package sammich.common;

import java.util.Map;

import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import sammich.SammichApplication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Starts the real application. No database is reachable, because it must stop before connecting. */
@ExtendWith(OutputCaptureExtension.class)
class TimezoneStartupTests {

	@ParameterizedTest
	@ValueSource(strings = { "", "   ", "Europe/Atlantis", "berlin", " Europe/Berlin" })
	void invalidTimezoneStopsStartup(String timezone, CapturedOutput output) {
		// Replaces the real environment variables, so the developer's shell cannot influence the test.
		StandardEnvironment environment = new StandardEnvironment();
		environment.getPropertySources()
			.replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, new MapPropertySource(
					StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
					Map.of("SAMMICH_DB_PASSWORD", "unused", "SAMMICH_TIMEZONE", timezone)));
		SpringApplication application = new SpringApplication(SammichApplication.class);
		application.setEnvironment(environment);

		assertThatThrownBy(() -> application.run("--server.port=0", "--management.server.port=0",
				"--spring.datasource.url=jdbc:postgresql://localhost:1/none"))
			.isInstanceOf(InvalidConfigurationPropertyValueException.class)
			.hasMessageContaining("SAMMICH_TIMEZONE");
		assertThat(output).contains("APPLICATION FAILED TO START")
			.contains("The environment variable SAMMICH_TIMEZONE must be a timezone such as Europe/Berlin.")
			.doesNotContain("\tat ");
	}

}
