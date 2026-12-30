package sammich.auth;

import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** Attacks on the login of apps. Each one must fail, and must not harm what is right. */
class OAuthAttackTests extends OAuthTests {

	private static final String REGISTERED = "https://app.example.org/oauth/callback";

	@ParameterizedTest
	@ValueSource(strings = { "https://attacker.example/oauth/callback", "https://app.example.org/oauth/Callback",
			"https://APP.example.org/oauth/callback", "HTTPS://app.example.org/oauth/callback",
			"https://app.example.org:443/oauth/callback", "https://app.example.org:8443/oauth/callback",
			"http://app.example.org/oauth/callback", "https://app.example.org/oauth/callback/",
			"https://app.example.org/oauth/callback/x", "https://app.example.org/oauth/", "https://app.example.org",
			"https://app.example.org/oauth/callback?x=1", "https://app.example.org/oauth/callback?",
			"https://app.example.org/oauth/callback#x", "https://user@app.example.org/oauth/callback",
			"https://app.example.org@attacker.example/oauth/callback", "https://app.example.org.attacker.example/oauth/callback",
			"https://app.example.org/oauth/x/../callback", "https://app.example.org/oauth/callback/..",
			"https://app.example.org/oauth/./callback", "https://app.example.org//oauth/callback",
			"https://app.example.org/oauth/%63allback", "https://app.example.org/oauth%2Fcallback",
			"https://app.example.org/oauth/%2e%2e/callback", "https://app.example.org\\oauth\\callback",
			"https://app.example.org/oauth/callback ", " https://app.example.org/oauth/callback",
			"https://app.example.org/oauth/callback\n", "https://app.example.org/oauth/callback\u0000",
			"http://localhost/oauth/callback", "javascript:alert(1)", "data:text/html,x", "null", "*" })
	void otherAddressIsNeverRedirectedTo(String redirectUri) {
		String clientId = register(REGISTERED);

		assertRefused(authorize(authorization(clientId, redirectUri)));
		assertRefused(authorize(with(authorization(clientId, redirectUri), "response_type", "token")));
		assertThat(count("oauth_request")).isZero();
	}

	@Test
	void onlyPortOfThisDeviceMayDiffer() {
		String clientId = register("http://localhost:3118/callback");

		for (String redirectUri : List.of("http://localhost:3118/other", "http://127.0.0.1:3118/callback",
				"http://localhost:3118/callback?x=1", "https://localhost:3118/callback", "http://LOCALHOST:3118/callback",
				"http://localhost:0/callback", "http://localhost:65536/callback", "http://localhost:3118@attacker.example/callback",
				"http://localhost.attacker.example:3118/callback")) {
			assertRefused(authorize(authorization(clientId, redirectUri)));
		}
	}

	@Test
	void unknownAppIsNeverRedirected() {
		String clientId = register(REGISTERED);

		for (String id : new String[] { null, "", UNKNOWN_ID, "1-1-1-1-1", clientId.toUpperCase() + " ", clientId + "x",
				"https://app.example.org/client.json", "' OR true --" }) {
			assertRefused(authorize(with(authorization(clientId, REGISTERED), "client_id", id)));
		}
		assertRefused(authorize(with(authorization(clientId, REGISTERED), "redirect_uri", null)));
		// Another app cannot use the address.
		assertRefused(authorize(authorization(register("https://attacker.example/"), REGISTERED)));
	}

	@ParameterizedTest
	@ValueSource(strings = { "client_id", "redirect_uri" })
	void repeatedTargetIsNeverRedirectedTo(String name) {
		Map<String, String> request = authorization(register(REGISTERED), REGISTERED);
		String query = form(request);

		assertRefused(get(AUTHORIZE + "?" + query + "&" + name + "=" + encode(request.get(name))));
		assertRefused(get(AUTHORIZE + "?" + query + "&" + name + "=https%3A%2F%2Fattacker.example"));
		assertRefused(get(AUTHORIZE + "?" + name + "=&" + query));
	}

	/** Every other error goes to the app. "-" means that the parameter is missing, "+" that it is sent twice. */
	@ParameterizedTest
	@CsvSource(textBlock = """
			response_type,         -,                               invalid_request
			response_type,         '',                              invalid_request
			response_type,         +,                               invalid_request
			response_type,         token,                           unsupported_response_type
			response_type,         code id_token,                   unsupported_response_type
			code_challenge,        -,                               invalid_request
			code_challenge,        +,                               invalid_request
			code_challenge,        short,                           invalid_request
			code_challenge,        AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=, invalid_request
			code_challenge_method, -,                               invalid_request
			code_challenge_method, plain,                           invalid_request
			code_challenge_method, s256,                            invalid_request
			code_challenge_method, +,                               invalid_request
			resource,              https://sammich.example.com,     invalid_target
			resource,              https://sammich.example.com/mcp/, invalid_target
			resource,              https://SAMMICH.example.com/mcp, invalid_target
			resource,              https://attacker.example/mcp,    invalid_target
			resource,              +,                               invalid_request
			scope,                 +,                               invalid_request
			""")
	void otherErrorsGoToTheApp(String name, String value, String error) {
		Map<String, String> request = authorization(register(REGISTERED), REGISTERED);
		HttpResponse<String> response = switch (value) {
			case "-" -> authorize(with(request, name, null));
			case "+" -> get(AUTHORIZE + "?" + form(request) + "&" + name + "=" + encode(request.get(name)));
			default -> authorize(with(request, name, value));
		};

		Map<String, String> answer = answer(location(response), REGISTERED);
		assertThat(answer.keySet()).containsExactly("error", "error_description", "state", "iss");
		assertThat(answer).containsEntry("error", error)
			.containsEntry("state", "example state&1")
			.containsEntry("iss", ISSUER);
		assertThat(response.headers().allValues("Referrer-Policy")).containsExactly("no-referrer");
		assertThat(count("oauth_request")).isZero();
	}

	/** It is unclear which state is right, so the answer has none. */
	@Test
	void repeatedStateIsNotSentBack() {
		String query = form(authorization(register(REGISTERED), REGISTERED));

		assertThat(answer(location(get(AUTHORIZE + "?" + query + "&state=other")), REGISTERED)).doesNotContainKey("state")
			.containsEntry("error", "invalid_request");
	}

	/** The state is the only text of the request in the answer, and stays one parameter. */
	@Test
	void stateCannotAddParametersOrHeaders() {
		String state = "x&code=attacker#\r\nSet-Cookie: a=b\u0000<script>ä🥪";
		Map<String, String> request = authorization(register(REGISTERED), REGISTERED);

		Map<String, String> error = answer(location(authorize(with(request, "state", state))), REGISTERED);
		assertThat(error).containsEntry("error", "invalid_request").containsEntry("state", state);

		String storable = state.replace("\u0000", "");
		String location = allow(requestId(with(request, "state", storable)));
		assertThat(location).doesNotContain("#", "\r", "\n", "<");
		assertThat(answer(location, REGISTERED)).containsEntry("state", storable);
	}

	@Test
	void malformedQueryIsRefused() throws Exception {
		String query = form(authorization(register(REGISTERED), REGISTERED));

		assertThat(raw("GET " + AUTHORIZE + "?" + query + "&x=%zz HTTP/1.1\r\nHost: localhost\r\n\r\n"))
			.startsWith("HTTP/1.1 400")
			.doesNotContain("Location");
		// Unknown parameters are ignored, also strange ones.
		requestIdOf(get(AUTHORIZE + "?" + query + "&%00=1&%0a=%0a"));
	}

	/** Every wrong exchange fails, and the code still works for the right app afterwards. */
	@Test
	void codeBelongsToItsRequest() {
		String clientId = register(REGISTERED);
		String otherApp = register(REGISTERED);
		Map<String, String> right = exchange(clientId, REGISTERED, code(clientId, REGISTERED));

		assertOAuthError(token(with(right, "client_id", otherApp)), 400, "invalid_grant");
		assertOAuthError(token(with(right, "redirect_uri", "https://app.example.org/other")), 400, "invalid_grant");
		assertOAuthError(token(with(right, "redirect_uri", null)), 400, "invalid_request");
		assertOAuthError(token(with(right, "code_verifier", VERIFIER + "x")), 400, "invalid_grant");
		// The challenge itself would be right for the method "plain".
		assertOAuthError(token(with(right, "code_verifier", challenge(VERIFIER))), 400, "invalid_grant");
		assertOAuthError(token(with(right, "code_verifier", null)), 400, "invalid_request");
		assertOAuthError(token(with(right, "code_verifier", "short")), 400, "invalid_request");
		assertOAuthError(token(with(right, "code_verifier", "x".repeat(129))), 400, "invalid_request");
		assertOAuthError(token(with(right, "resource", "https://attacker.example/mcp")), 400, "invalid_target");
		assertOAuthError(token(with(right, "code", null)), 400, "invalid_request");
		assertOAuthError(token(with(right, "code", Secrets.random())), 400, "invalid_grant");
		assertOAuthError(token(with(right, "client_id", null)), 400, "invalid_request");
		assertOAuthError(token(with(right, "client_id", UNKNOWN_ID)), 401, "invalid_client");
		assertThat(appTokens()).isZero();

		accessToken(token(right));
	}

	@Test
	void secondUseOfCodeRevokesItsToken() {
		String clientId = register(REGISTERED);
		Map<String, String> exchange = exchange(clientId, REGISTERED, code(clientId, REGISTERED));
		String other = accessToken(token(exchange(clientId, REGISTERED, code(clientId, REGISTERED))));
		String token = accessToken(token(exchange));
		assertThat(mcp(token).statusCode()).isEqualTo(200);

		// Also long after the code has expired, and after everything was cleaned up.
		this.clock.set("2027-03-01T00:00:00Z");
		register(REGISTERED);
		assertOAuthError(token(exchange), 400, "invalid_grant");

		assertProblem(mcp(token), 401, "UNAUTHORIZED");
		assertThat(mcp(other).statusCode()).isEqualTo(200);
		assertOAuthError(token(exchange), 400, "invalid_grant");
		assertThat(appTokens()).isEqualTo(2);
	}

	@Test
	void codeIsValidFor60Seconds() {
		String clientId = register(REGISTERED);
		String early = code(clientId, REGISTERED);
		String late = code(clientId, REGISTERED);

		this.clock.set("2026-12-29T18:42:59.999Z");
		accessToken(token(exchange(clientId, REGISTERED, early)));
		this.clock.set("2026-12-29T18:43:00Z");
		assertOAuthError(token(exchange(clientId, REGISTERED, late)), 400, "invalid_grant");
	}

	@ParameterizedTest
	@ValueSource(strings = { "grant_type", "code", "redirect_uri", "client_id", "code_verifier", "resource" })
	void repeatedParameterOfExchangeIsRefused(String name) {
		String clientId = register(REGISTERED);
		Map<String, String> exchange = exchange(clientId, REGISTERED, code(clientId, REGISTERED));

		assertOAuthError(send(withForm(request(TOKEN), form(exchange) + "&" + name + "=" + encode(exchange.get(name)))),
				400, "invalid_request");
		accessToken(token(exchange));
	}

	@ParameterizedTest
	@ValueSource(strings = { "refresh_token", "client_credentials", "password", "implicit",
			"urn:ietf:params:oauth:grant-type:jwt-bearer" })
	void otherGrantsDoNotExist(String grantType) {
		String clientId = register(REGISTERED);

		assertOAuthError(token(with(exchange(clientId, REGISTERED, "x"), "grant_type", grantType)), 400,
				"unsupported_grant_type");
		assertOAuthError(token(with(exchange(clientId, REGISTERED, "x"), "grant_type", null)), 400, "invalid_request");
	}

	@Test
	void credentialsInAddressAreIgnored() {
		String clientId = register(REGISTERED);
		Map<String, String> exchange = exchange(clientId, REGISTERED, code(clientId, REGISTERED));

		assertOAuthError(send(withForm(request(TOKEN + "?" + form(exchange)), "")), 400, "invalid_request");
		assertOAuthError(send(withForm(request(TOKEN + "?code=" + exchange.get("code")), form(with(exchange, "code", null)))),
				400, "invalid_request");
	}

	@Test
	void secretMustBeRightAndSentOnce() {
		JsonNode app = json(registered("{\"redirect_uris\": [\"" + REGISTERED + "\"]}"));
		String clientId = app.path("client_id").asString();
		String secret = app.path("client_secret").asString();
		String openApp = register(REGISTERED);
		Map<String, String> exchange = exchange(clientId, REGISTERED, code(clientId, REGISTERED));
		String body = form(exchange);

		assertOAuthError(token(exchange), 401, "invalid_client");
		assertOAuthError(token(with(exchange, "client_secret", secret + "x")), 401, "invalid_client");
		assertOAuthError(send(withForm(request(TOKEN), body).header("Authorization", OAuthFlowTests.basic(clientId, "x"))),
				401, "invalid_client");
		assertOAuthError(send(withForm(request(TOKEN), body).header("Authorization", "Basic %%%")), 400, "invalid_request");
		assertOAuthError(send(withForm(request(TOKEN), body).header("Authorization", "Bearer " + secret)), 400,
				"invalid_request");
		assertOAuthError(send(withForm(request(TOKEN), body).header("Authorization", OAuthFlowTests.basic(openApp, secret))),
				400, "invalid_request");
		assertOAuthError(send(withForm(request(TOKEN), body + "&client_secret=" + secret).header("Authorization",
				OAuthFlowTests.basic(clientId, secret))), 400, "invalid_request");
		// An app that has no secret must not send one.
		assertOAuthError(token(with(exchange(openApp, REGISTERED, "x"), "client_secret", secret)), 401, "invalid_client");
		assertThat(appTokens()).isZero();

		accessToken(send(withForm(request(TOKEN), body).header("Authorization", OAuthFlowTests.basic(clientId, secret))));
	}

	@Test
	void onlyOwnerDecides() {
		String clientId = register(REGISTERED);
		String id = requestId(authorization(clientId, REGISTERED));
		String path = CONNECTIONS + id;
		String allow = "{\"allow\": true}";
		String session = credential(TokenKind.SESSION);

		assertUnauthorized(get(path));
		assertUnauthorized(post(path, allow));
		assertUnauthorized(send(withJson(request(path).header("X-Requested-With", "sammich"), "POST", allow)));
		for (TokenKind kind : List.of(TokenKind.ASSISTANT, TokenKind.SHORTCUT, TokenKind.WIDGET)) {
			assertProblem(send(bearer(path, credential(kind)).GET()), 403, "FORBIDDEN");
			assertProblem(send(withJson(bearer(path, credential(kind)), "POST", allow)), 403, "FORBIDDEN");
		}
		// Another website cannot add the header.
		assertProblem(send(withJson(withCookie(path, session), "POST", allow)), 403, "FORBIDDEN");
		for (String body : List.of("{}", "{\"allow\": null}", "{\"allow\": \"true\"}", "{\"allow\": 1}", "true",
				"{\"allow\": true, \"x\": 1}", "{\"allow\": false, \"allow\": true}")) {
			assertProblem(send(withJson(session(path, session), "POST", body)), 400, "VALIDATION_FAILED");
		}
		assertThat(count("oauth_code")).isZero();

		allow(id);
		// The decision is made. Neither the same nor the other one can follow.
		assertProblem(decide(id, true), 404, "NOT_FOUND");
		assertProblem(decide(id, false), 404, "NOT_FOUND");
		assertProblem(send(session(path, session).GET()), 404, "NOT_FOUND");
		assertThat(count("oauth_code")).isEqualTo(1);
	}

	@Test
	void requestsThatDoNotExistOrEndedCannotBeAllowed() {
		String id = requestId(authorization(register(REGISTERED), REGISTERED));

		assertProblem(decide(UNKNOWN_ID, true), 404, "NOT_FOUND");
		assertProblem(decide("x", true), 400, "VALIDATION_FAILED");
		this.clock.set("2026-12-29T18:52:00Z");
		assertProblem(decide(id, true), 404, "NOT_FOUND");
		assertProblem(send(session(CONNECTIONS + id, credential(TokenKind.SESSION)).GET()), 404, "NOT_FOUND");
		this.clock.set("2026-12-29T18:51:59Z");
		allow(id);
	}

	/** Nothing is remembered, not even for an app that has a token. */
	@Test
	void ownerDecidesEveryTime() {
		String clientId = register(REGISTERED);
		accessToken(token(exchange(clientId, REGISTERED, code(clientId, REGISTERED))));

		requestId(authorization(clientId, REGISTERED));
		requestId(with(authorization(clientId, REGISTERED), "prompt", "none"));
		assertThat(count("oauth_code")).isEqualTo(1);
	}

	@ParameterizedTest
	@ValueSource(strings = { "[]", "null", "\"https://app.example.org/\"", "[1]", "[null]", "[\"\"]",
			"[\"javascript:alert(1)\"]", "[\"JavaScript:alert(1)\"]", "[\"data:text/html,x\"]",
			"[\"http://app.example.org/\"]", "[\"http://192.168.0.2/\"]", "[\"https://app.example.org/#x\"]",
			"[\"https://user@app.example.org/\"]", "[\"https://app.example.org/\", \"javascript:alert(1)\"]",
			"[\"https://a.example/1\", \"https://a.example/2\", \"https://a.example/3\", \"https://a.example/4\", "
					+ "\"https://a.example/5\", \"https://a.example/6\", \"https://a.example/7\", \"https://a.example/8\", "
					+ "\"https://a.example/9\", \"https://a.example/10\", \"https://a.example/11\"]" })
	void unsafeAddressesCannotBeRegistered(String redirectUris) {
		assertOAuthError(post(REGISTER, "{\"redirect_uris\": " + redirectUris + "}"), 400, "invalid_redirect_uri");
		assertOAuthError(post(REGISTER, "{}"), 400, "invalid_redirect_uri");
		assertThat(count("oauth_app")).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "{", "[]", "null", "5", "{\"redirect_uris\": [\"https://a.example/\"]} x",
			"{\"redirect_uris\": [\"https://a.example/\"], \"redirect_uris\": [\"https://b.example/\"]}",
			"{\"redirect_uris\": [\"https://a.example/\"], \"client_name\": 5}",
			"{\"redirect_uris\": [\"https://a.example/\"], \"client_name\": \" \"}",
			"{\"redirect_uris\": [\"https://a.example/\"], \"client_name\": \"a\\u0000b\"}",
			"{\"redirect_uris\": [\"https://a.example/\"], \"client_name\": \"a\\nb\"}",
			"{\"redirect_uris\": [\"https://a.example/\"], \"client_name\": \"a\\u001b[31mb\"}",
			"{\"redirect_uris\": [\"https://a.example/\"], \"client_name\": \"a\\u202eb\"}",
			"{\"redirect_uris\": [\"https://a.example/\"], \"client_name\": \"a\\u200bb\"}",
			"{\"redirect_uris\": [\"https://a.example/\"], \"client_name\": \"a\\ud800b\"}",
			"{\"redirect_uris\": [\"https://a.example/\"], \"grant_types\": [\"client_credentials\"]}",
			"{\"redirect_uris\": [\"https://a.example/\"], \"grant_types\": \"authorization_code\"}",
			"{\"redirect_uris\": [\"https://a.example/\"], \"response_types\": [\"token\"]}",
			"{\"redirect_uris\": [\"https://a.example/\"], \"token_endpoint_auth_method\": \"private_key_jwt\"}" })
	void invalidMetadataCannotBeRegistered(String metadata) {
		assertOAuthError(post(REGISTER, metadata), 400, "invalid_client_metadata");
		assertThat(count("oauth_app")).isZero();
	}

	@Test
	void longestAddressesAreChecked() {
		String longest = "https://app.example.org/?x=" + "%41x".repeat(493);
		assertThat(longest).hasSizeBetween(1997, 2000);
		String clientId = register(longest);

		requestId(authorization(clientId, longest));
		assertRefused(authorize(authorization(clientId, longest.replaceFirst(".$", "y"))));
		assertOAuthError(post(REGISTER, "{\"redirect_uris\": [\"https://app.example.org/" + "x".repeat(60_000) + "\"]}"), 400,
				"invalid_redirect_uri");
		assertRefused(authorize(authorization(clientId, "https://app.example.org/" + "x".repeat(6000))));
	}

	@Test
	void namesHaveLimitedLength() {
		String metadata = "{\"redirect_uris\": [\"https://a.example/\"], \"client_name\": \"%s\"}";

		registered(metadata.formatted("🥪".repeat(100)));
		assertOAuthError(post(REGISTER, metadata.formatted("x".repeat(101))), 400, "invalid_client_metadata");
	}

	/** HTML in a name is only text: the answer is JSON, and browsers must not guess another type. */
	@Test
	void htmlInNameStaysText() {
		String name = "<img src=x onerror=alert(1)>";
		String clientId = json(registered("""
				{"client_name": "%s", "redirect_uris": ["%s"], "token_endpoint_auth_method": "none"}""".formatted(name,
				REGISTERED)))
			.path("client_id")
			.asString();

		HttpResponse<String> response = send(session(CONNECTIONS + requestId(authorization(clientId, REGISTERED)),
				credential(TokenKind.SESSION))
			.GET());

		assertThat(json(response).path("name").asString()).isEqualTo(name);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
		assertThat(response.headers().allValues("X-Content-Type-Options")).containsExactly("nosniff");
	}

	@Test
	void nothingElseIsOpen() {
		for (String path : List.of("/oauth", "/oauth/", "/oauth/x", AUTHORIZE, "/oauth/token/", "/oauth/register/x",
				"/oauth/revoke", "/oauth/introspect", "/.well-known/oauth-authorization-server", "/connect")) {
			assertUnauthorized(post(path, "{}"));
		}
		for (String method : List.of("PUT", "PATCH", "DELETE", "OPTIONS")) {
			assertUnauthorized(send(request(REGISTER).method(method, BodyPublishers.noBody())));
		}
		assertProblem(get("/.well-known/openid-configuration"), 404, "NOT_FOUND");
		assertProblem(post(REGISTER, " ".repeat(65_537)), 413, "REQUEST_TOO_LARGE");
	}

}
