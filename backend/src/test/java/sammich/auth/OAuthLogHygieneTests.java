package sammich.auth;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** No code, secret, token, name of an app or query may reach the log, whatever fails and however much is logged. */
@ExtendWith(OutputCaptureExtension.class)
class OAuthLogHygieneTests extends OAuthTests {

	private static final String NAME = "Zanzibarkeks";

	private static final String STATE = "Quixotmarke";

	private static final String HOST = "xylophon.example.org";

	private final LoggingSystem logging = LoggingSystem.get(getClass().getClassLoader());

	@AfterEach
	void resetLevel() {
		this.logging.setLogLevel(LoggingSystem.ROOT_LOGGER_NAME, LogLevel.INFO);
	}

	@ParameterizedTest
	@EnumSource(names = { "INFO", "DEBUG" })
	void requestsLeaveNothingInLog(LogLevel level, CapturedOutput output) throws Exception {
		this.logging.setLogLevel(LoggingSystem.ROOT_LOGGER_NAME, level);
		String redirectUri = "https://" + HOST + "/callback";
		JsonNode app = json(registered("{\"client_name\": \"" + NAME + "\", \"redirect_uris\": [\"" + redirectUri + "\"]}"));
		String clientId = app.path("client_id").asString();
		String secret = app.path("client_secret").asString();
		Map<String, String> request = with(authorization(clientId, redirectUri), "state", STATE);
		String id = requestId(request);
		String session = credential(TokenKind.SESSION);
		send(session(CONNECTIONS + id, session).GET());
		String code = answer(allow(id), redirectUri).get("code");
		Map<String, String> exchange = with(exchange(clientId, redirectUri, code), "client_secret", secret);
		String token = accessToken(token(exchange));
		assertThat(mcp(token).statusCode()).isEqualTo(200);

		// Everything that fails.
		location(authorize(with(request, "code_challenge", null)));
		assertRefused(authorize(with(request, "redirect_uri", redirectUri + NAME)));
		assertRefused(authorize(with(request, "client_id", NAME)));
		assertThat(raw("GET " + AUTHORIZE + "?" + form(request) + "&" + NAME + "=%zz HTTP/1.1\r\nHost: localhost\r\n\r\n"))
			.startsWith("HTTP/1.1 400");
		assertOAuthError(token(exchange), 400, "invalid_grant");
		assertOAuthError(token(with(exchange, "client_secret", secret + "x")), 401, "invalid_client");
		assertOAuthError(send(withForm(request(TOKEN), form(exchange) + "&" + NAME + "=%zz")), 400, "invalid_request");
		assertOAuthError(post(REGISTER, "{\"" + NAME + "\": " + NAME), 400, "invalid_client_metadata");
		assertThat(raw("GET " + AUTHORIZE + "?state=" + STATE + "&x=^{ HTTP/1.1\r\nHost: localhost\r\n" + NAME + "\r\n\r\n"))
			.startsWith("HTTP/1.1 400");
		String next = requestId(request);
		this.jdbcTemplate.execute("ALTER TABLE oauth_code ADD CONSTRAINT test_failure CHECK (app_id IS NULL) NOT VALID");
		this.jdbcTemplate.execute("ALTER TABLE oauth_app ADD CONSTRAINT test_failure CHECK (name = 'x') NOT VALID");
		try {
			assertProblem(decide(next, true), 500, "INTERNAL_ERROR");
			assertProblem(post(REGISTER, "{\"client_name\": \"" + NAME + "\", \"redirect_uris\": [\"" + redirectUri + "\"]}"),
					500, "INTERNAL_ERROR");
		}
		finally {
			this.jdbcTemplate.execute("ALTER TABLE oauth_code DROP CONSTRAINT test_failure");
			this.jdbcTemplate.execute("ALTER TABLE oauth_app DROP CONSTRAINT test_failure");
		}

		// Shows that the capture works and that unexpected errors can still be found.
		assertThat(output).contains("Unexpected error", "(SQL state 23514)", "OAuthConnections.createCode");
		if (level == LogLevel.DEBUG) {
			assertThat(output).contains(" DEBUG ");
		}
		for (String value : List.of(NAME, STATE, HOST, secret, code, token, session, Secrets.hash(secret), Secrets.hash(code),
				Secrets.hash(token), VERIFIER, challenge(VERIFIER), "code_challenge=", "client_id=", "state=")) {
			// The message shows only where the value was found, and not the log with all values.
			assertThat(output.getAll().lines().filter((line) -> line.toLowerCase().contains(value.toLowerCase())).limit(3))
				.as("Lines with a value that must not be logged")
				.isEmpty();
		}
	}

	@Test
	void blockedAddressIsLoggedWithoutNames(CapturedOutput output) {
		for (int i = 0; i < 11; i++) {
			post(REGISTER, "{\"client_name\": \"" + NAME + "\", \"redirect_uris\": [\"https://" + HOST + "/\"]}");
		}

		assertThat(output).contains("after too many registrations").doesNotContain(NAME, HOST);
	}

}
