package sammich.auth;

import java.util.HashMap;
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

import sammich.SammichApplication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Starts the real application. No database is reachable, because it must stop before connecting. */
@ExtendWith(OutputCaptureExtension.class)
class OwnerPasswordStartupTests {

	private static final String DATABASE_PASSWORD = "Quixotkuchen";

	@Test
	void missingPasswordStopsStartup(CapturedOutput output) {
		assertStartupFails(null, output);
	}

	/** The last two have 11 characters, but more bytes and Java chars. */
	@ParameterizedTest
	@ValueSource(strings = { "", "   ", "                ", "Zanzibarkek", "Zänzibärkek", "Zanzibarke🥪", "Zanz${ibar}" })
	void unusablePasswordStopsStartup(String password, CapturedOutput output) {
		assertStartupFails(password, output);

		if (!password.isBlank()) {
			assertThat(output).doesNotContain(password, "ibar");
		}
	}

	/** A placeholder that cannot be resolved would otherwise end up in an error message. */
	@Test
	void acceptsTwelveCharactersAndDoesNotResolvePlaceholders() {
		StandardEnvironment environment = environment("Zanz${ibar}x");

		assertThat(OwnerPassword.read(environment)).isEqualTo("Zanz${ibar}x");
		assertThat(new OwnerPassword(environment).matches("Zanz${ibar}x")).isTrue();
		assertThat(new OwnerPassword(environment).matches("Zanz${ibar}y")).isFalse();
	}

	private static void assertStartupFails(String password, CapturedOutput output) {
		SpringApplication application = new SpringApplication(SammichApplication.class);
		application.setEnvironment(environment(password));

		assertThatThrownBy(() -> application.run("--server.port=0", "--management.server.port=0",
				"--spring.datasource.url=jdbc:postgresql://localhost:1/none"))
			.hasRootCauseInstanceOf(InvalidOwnerPasswordException.class);
		assertThat(output).contains("APPLICATION FAILED TO START")
			.contains("The environment variable SAMMICH_OWNER_PASSWORD is missing, blank or shorter than 12 characters.")
			.doesNotContain(DATABASE_PASSWORD);
	}

	/** Replaces the real environment variables, so the developer's shell cannot influence the test. */
	private static StandardEnvironment environment(String password) {
		Map<String, Object> variables = new HashMap<>(Map.of("SAMMICH_DB_PASSWORD", DATABASE_PASSWORD));
		if (password != null) {
			variables.put("SAMMICH_OWNER_PASSWORD", password);
		}
		StandardEnvironment environment = new StandardEnvironment();
		environment.getPropertySources()
			.replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, new MapPropertySource(
					StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, variables));
		return environment;
	}

}
