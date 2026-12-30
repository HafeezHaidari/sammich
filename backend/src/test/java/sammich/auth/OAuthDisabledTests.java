package sammich.auth;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** Without a public address, also with the dashboard, which answers unknown paths itself. */
@TestPropertySource(properties = "sammich.dashboard.location=classpath:/example-dashboard/")
class OAuthDisabledTests extends AuthTests {

	@Test
	void oauthDoesNotExist() {
		for (String path : List.of("/.well-known/oauth-protected-resource", "/.well-known/oauth-protected-resource/mcp",
				"/.well-known/oauth-authorization-server", "/oauth/authorize", "/oauth/authorize?client_id=" + UNKNOWN_ID)) {
			assertProblem(get(path), 404, "NOT_FOUND");
		}
		assertProblem(post("/oauth/register", "{\"redirect_uris\": [\"https://app.example.org/\"]}"), 404, "NOT_FOUND");
		assertProblem(send(OAuthTests.withForm(request("/oauth/token"), "grant_type=authorization_code")), 404, "NOT_FOUND");
		String session = credential(TokenKind.SESSION);
		assertProblem(send(session("/api/v1/connections/" + UNKNOWN_ID, session).GET()), 404, "NOT_FOUND");
		assertProblem(send(withJson(session("/api/v1/connections/" + UNKNOWN_ID, session), "POST", "{\"allow\": true}")), 404,
				"NOT_FOUND");
	}

	@Test
	void fixedTokensWorkAsBefore() {
		assertUnauthorized(post("/mcp", OAuthTests.PING));
		assertThat(send(withJson(bearer("/mcp", credential(TokenKind.ASSISTANT)), "POST", OAuthTests.PING)).statusCode())
			.isEqualTo(200);
	}

}
