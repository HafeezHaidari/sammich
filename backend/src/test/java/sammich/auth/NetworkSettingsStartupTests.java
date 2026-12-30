package sammich.auth;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.mock.env.MockEnvironment;

import sammich.SammichApplication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Starts the real application. No database is reachable, because it must stop before connecting. */
@ExtendWith(OutputCaptureExtension.class)
class NetworkSettingsStartupTests {

	@ParameterizedTest
	@ValueSource(strings = { "", " ", "sammich.example.com", "http://sammich.example.com", "ftp://sammich.example.com",
			"https://sammich.example.com/", "https://sammich.example.com/app", "https://sammich.example.com?x=1",
			"https://sammich.example.com#x", "https://user@sammich.example.com", "https://sammich.example.com:",
			"https://sammich.example.com:0", "https://sammich.example.com:65536", "https://", "https://exa mple.com",
			" https://sammich.example.com", "http://localhost.example.com", "http://127.0.0.1:8080", "${missing}" })
	void invalidPublicUrlStopsStartup(String url, CapturedOutput output) {
		assertStartupFails("SAMMICH_PUBLIC_URL", url, output);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", " ", ",", "10.0.0.1,", "10.0.0.1,,10.0.0.2", "10.0.0.1 10.0.0.2", "proxy", "localhost",
			"10.0.0", "10", "10.0.0.256", "10.0.0.0/33", "10.0.0.0/", "10.0.0.0/-1", "10.0.0.0/8/8", "10.0.0.1/8",
			"2001:db8::/129", "2001:db8::1/64", "::ffff:10.0.0.0/104", "[::1]", "10.0.0.1:80", "*", "${missing}" })
	void invalidProxiesStopStartup(String proxies, CapturedOutput output) {
		assertStartupFails("SAMMICH_TRUSTED_PROXIES", proxies, output);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", " ", ",", "*", "null", "https://app.example.com,", "https://app.example.com/",
			"https://app.example.com https://x.example.com", "http://app.example.com", "https://*.example.com", "app.example.com",
			"${missing}" })
	void invalidOriginsStopStartup(String origins, CapturedOutput output) {
		assertStartupFails("SAMMICH_ALLOWED_ORIGINS", origins, output);
	}

	@ParameterizedTest
	@CsvSource({ "https://sammich.example.com, https://sammich.example.com",
			"HTTPS://Sammich.Example.com:443, https://sammich.example.com",
			"https://sammich.example.com:8443, https://sammich.example.com:8443",
			"http://localhost, http://localhost", "http://localhost:80, http://localhost",
			"http://localhost:8080, http://localhost:8080", "https://[2001:db8::1]:8443, https://[2001:db8::1]:8443" })
	void acceptsPublicUrl(String url, String origin) {
		MockEnvironment environment = new MockEnvironment().withProperty("SAMMICH_PUBLIC_URL", url);

		assertThat(AllowedOrigins.publicOrigin(environment)).hasValue(origin);
	}

	@Test
	void allAreOptional() {
		assertThat(AllowedOrigins.additionalOrigins(new MockEnvironment())).isEmpty();
		assertThat(AllowedOrigins.publicOrigin(new MockEnvironment())).isEmpty();
		assertThat(TrustedProxies.read(new MockEnvironment())).isEmpty();
	}

	private static void assertStartupFails(String variable, String value, CapturedOutput output) {
		// Replaces the real environment variables, so the developer's shell cannot influence the test.
		StandardEnvironment environment = new StandardEnvironment();
		environment.getPropertySources()
			.replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, new MapPropertySource(
					StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
					Map.of("SAMMICH_DB_PASSWORD", "unused", variable, value)));
		SpringApplication application = new SpringApplication(SammichApplication.class);
		application.setEnvironment(environment);

		assertThatThrownBy(() -> application.run("--server.port=0", "--management.server.port=0",
				"--spring.datasource.url=jdbc:postgresql://localhost:1/none"))
			.isInstanceOf(InvalidConfigurationPropertyValueException.class);
		assertThat(output).contains("APPLICATION FAILED TO START")
			.contains("The environment variable " + variable + " must be")
			.doesNotContain("\tat ");
	}

}
