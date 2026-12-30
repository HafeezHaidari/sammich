package sammich.auth;

import java.net.http.HttpRequest.BodyPublishers;
import java.util.HexFormat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;

/** Sends credentials that fail in every way. No password, token, hash or label may reach the log. */
@ExtendWith(OutputCaptureExtension.class)
class AuthLogHygieneTests extends AuthTests {

	private static final String PASSWORD = "Zanzibarkeks";

	private static final String LABEL = "Quixotmarke";

	private static final String TOKEN = "Xylophonschluessel";

	@Test
	void failuresLeaveNoSecretsInLog(CapturedOutput output) throws Exception {
		String session = credential(TokenKind.SESSION);
		String widget = credential(TokenKind.WIDGET);
		String rightPassword = "{\"password\": \"" + OWNER_PASSWORD.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}";
		String token = "{\"kind\": \"WIDGET\", \"label\": \"" + LABEL + "\"}";

		assertUnauthorized(post(LOGIN, "{\"password\": \"" + PASSWORD + "\"}"));
		for (String body : new String[] { "{\"password\": " + PASSWORD + "}", "{\"" + PASSWORD + "\": 1}", "\"" + PASSWORD,
				"{\"password\": [\"" + PASSWORD + "\"]}", rightPassword + "x" }) {
			assertProblem(post(LOGIN, body), 400, "VALIDATION_FAILED");
		}
		assertProblem(send(request(LOGIN).header("Content-Type", "text/plain").POST(BodyPublishers.ofString(rightPassword))),
				415, "REQUEST_NOT_SUPPORTED");

		assertUnauthorized(send(bearer(TODAY, TOKEN).GET()));
		assertUnauthorized(send(bearer(TODAY, "sammich_" + TOKEN + "A".repeat(43 - TOKEN.length())).GET()));
		assertUnauthorizedWithoutSession(send(session(TODAY, TOKEN).GET()));
		assertUnauthorized(send(request(TODAY).header("Cookie", "=" + TOKEN + "; \"" + TOKEN).GET()));
		assertUnauthorized(send(bearer("/api//v1;" + TOKEN, TOKEN).GET()));
		assertThat(raw("GET " + TODAY + " HTTP/1.1\r\nHost: localhost\r\nAuthorization: Bearer " + TOKEN
				+ "\u0085\r\n\r\n")).startsWith("HTTP/1.1 401");
		for (String line : new String[] { "Authorization : Bearer " + TOKEN, "Author ization: Bearer " + TOKEN, TOKEN,
				"Cookie: __Host-sammich_session=\"" + TOKEN, "Cookie: " + TOKEN + "\u0001=x" }) {
			assertThat(raw("GET " + TODAY + "?token=" + TOKEN + "%zz HTTP/1.1\r\nHost: localhost\r\n" + line + "\r\n\r\n"))
				.startsWith("HTTP/1.1 40");
		}
		assertProblem(send(bearer(TOKENS, widget).GET()), 403, "FORBIDDEN");

		assertProblem(send(withJson(session(TOKENS, session), "POST", token.replace("WIDGET", TOKEN))), 400,
				"VALIDATION_FAILED");
		assertProblem(send(session(TOKENS + "/" + TOKEN, session).DELETE()), 400, "VALIDATION_FAILED");
		// The database refuses the new token and the new session.
		this.jdbcTemplate.execute("ALTER TABLE access_token ADD CONSTRAINT test_failure CHECK (label = 'Example') NOT VALID");
		try {
			assertProblem(send(withJson(bearer(TOKENS, widget), "POST", token)), 403, "FORBIDDEN");
			assertProblem(post(LOGIN, rightPassword), 500, "INTERNAL_ERROR");
			// Writing the last use fails too, because the check also applies to the updated session.
			assertProblem(send(withJson(session(TOKENS, session), "POST", token)), 500, "INTERNAL_ERROR");
		}
		finally {
			this.jdbcTemplate.execute("ALTER TABLE access_token DROP CONSTRAINT test_failure");
		}
		// The lookup of the credential itself fails.
		this.jdbcTemplate.execute("ALTER TABLE access_token RENAME TO access_token_moved");
		try {
			assertProblem(send(bearer(TODAY, widget).GET()), 500, "INTERNAL_ERROR");
			assertProblem(send(session("/api//v1", session).GET()), 500, "INTERNAL_ERROR");
			// Without a credential to look up, the database is not needed.
			assertUnauthorized(get(TODAY));
		}
		finally {
			this.jdbcTemplate.execute("ALTER TABLE access_token_moved RENAME TO access_token");
		}

		// Shows that the capture works and that unexpected errors can still be found.
		assertThat(output).contains("Unexpected error", "(SQL state 23514)", "(SQL state 42P01)",
				"AccessTokenService.insert", "AccessTokenService.authenticate");
		assertThat(output.getAll()).doesNotContainIgnoringCase(PASSWORD)
			.doesNotContainIgnoringCase(LABEL)
			.doesNotContainIgnoringCase(TOKEN)
			.doesNotContain("sammich_", OWNER_PASSWORD, "Grüße", "using generated security password", hashOf(session),
					hashOf(widget));
	}

	/** Only the address of the blocked client is logged, once. */
	@Test
	void rejectedRequestsLeaveNothingButAddressInLog(CapturedOutput output) {
		String assistant = credential(TokenKind.ASSISTANT);
		String widget = credential(TokenKind.WIDGET);
		String large = "{\"password\": \"" + PASSWORD + " ".repeat(70_000) + "\"}";

		assertProblem(post(LOGIN, large), 413, "REQUEST_TOO_LARGE");
		assertProblem(send(withJson(bearer("/mcp", assistant), "POST", large)), 413, "REQUEST_TOO_LARGE");
		assertProblem(send(withJson(bearer("/mcp", assistant).header("Origin", "https://" + LABEL + ".example.com"), "POST",
				large)), 403, "FORBIDDEN");
		for (int i = 0; i < 5; i++) {
			assertUnauthorized(post(LOGIN, "{\"password\": \"" + PASSWORD + "\"}"));
			assertUnauthorized(send(bearer(TODAY + "?" + LABEL, TOKEN).GET()));
		}
		for (int i = 0; i < 3; i++) {
			assertRateLimited(post(LOGIN, "{\"password\": \"" + PASSWORD + "\"}"), 900);
			assertRateLimited(send(bearer(TODAY + "?" + LABEL, TOKEN).GET()), 900);
			assertRateLimitedWithoutSession(send(session(TODAY, TOKEN).GET()), 900);
		}

		assertThat(output.getAll().lines().filter((line) -> line.contains("Blocked "))).singleElement()
			.asString()
			.matches(".*Blocked (127\\.0\\.0\\.1|0:0:0:0:0:0:0:0/64) after too many failed attempts");
		assertThat(output.getAll()).doesNotContainIgnoringCase(PASSWORD)
			.doesNotContainIgnoringCase(LABEL)
			.doesNotContainIgnoringCase(TOKEN)
			.doesNotContain("sammich_", LOGIN, TODAY, "/mcp", hashOf(assistant), hashOf(widget));
	}

	/** A failed write of the last use is reported, but without details. */
	@Test
	void failedWriteOfLastUseIsLoggedWithoutDetails(CapturedOutput output) {
		String widget = credential(TokenKind.WIDGET);
		this.jdbcTemplate.execute("ALTER TABLE access_token ADD CONSTRAINT test_failure CHECK (last_used_at IS NULL)");
		try {
			assertThat(send(bearer(TODAY, widget).GET()).statusCode()).isEqualTo(200);
		}
		finally {
			this.jdbcTemplate.execute("ALTER TABLE access_token DROP CONSTRAINT test_failure");
		}

		assertThat(output).contains("Could not store the last use of an access token")
			.doesNotContain("sammich_", hashOf(widget), "test_failure");
	}

	private static String hashOf(String token) {
		return HexFormat.of().formatHex(Sha256.hash(token));
	}

}
