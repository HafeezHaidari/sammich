package sammich.auth;

import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** What works: discovery, the ways of the providers, and what the owner sees. */
class OAuthFlowTests extends OAuthTests {

	@ParameterizedTest
	@ValueSource(strings = { "/.well-known/oauth-protected-resource", "/.well-known/oauth-protected-resource/mcp" })
	void describesResource(String path) {
		HttpResponse<String> response = get(path);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
		assertThat(response.body()).isEqualTo("""
				{"resource":"https://sammich.example.com/mcp",\
				"authorization_servers":["https://sammich.example.com"],\
				"scopes_supported":["diary"],\
				"bearer_methods_supported":["header"],\
				"resource_name":"Sammich"}""");
	}

	/** The addresses come from the settings, whatever the request says. */
	@Test
	void describesServer() {
		HttpResponse<String> response = send(request("/.well-known/oauth-authorization-server")
			.header("X-Forwarded-Host", "attacker.example")
			.header("X-Forwarded-Proto", "http")
			.header("Forwarded", "host=attacker.example")
			.GET());

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
		assertThat(response.body()).isEqualTo("""
				{"issuer":"https://sammich.example.com",\
				"authorization_endpoint":"https://sammich.example.com/oauth/authorize",\
				"token_endpoint":"https://sammich.example.com/oauth/token",\
				"registration_endpoint":"https://sammich.example.com/oauth/register",\
				"scopes_supported":["diary"],\
				"response_types_supported":["code"],\
				"response_modes_supported":["query"],\
				"grant_types_supported":["authorization_code"],\
				"token_endpoint_auth_methods_supported":["none","client_secret_post","client_secret_basic"],\
				"code_challenge_methods_supported":["S256"],\
				"authorization_response_iss_parameter_supported":true}""");
	}

	@Test
	void mcpTellsHowToLogIn() {
		for (HttpResponse<String> response : List.of(get("/mcp"), post("/mcp", PING), mcp(UNKNOWN_TOKEN), get("/mcp/x"))) {
			assertProblem(response, 401, "UNAUTHORIZED");
			assertThat(response.headers().allValues("WWW-Authenticate")).containsExactly(CHALLENGE_401);
		}
		assertUnauthorized(get(TODAY));
	}

	/**
	 * What the providers document, as a JSON registration, an address, whether "resource" is sent, and how the secret is
	 * sent. Their pages have no complete examples, so the fields come from their descriptions.
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			ChatGPT stable     | none                | true  | https://chatgpt.com/connector_platform_oauth_redirect
			ChatGPT callback   | none                | true  | https://chatgpt.com/connector/oauth/AbC_123-x
			ChatGPT with secret| client_secret_post  | true  | https://chatgpt.com/connector_platform_oauth_redirect
			Gemini             | client_secret_post  | false | https://oauth-redirect.googleusercontent.com/r/user_bound_custom-mcp-1-sammich_example_com
			Gemini app         | client_secret_basic | false | https://oauth-redirect.googleusercontent.com/a/example.app
			Gemini sandbox     | none                | false | https://oauth-redirect-sandbox.googleusercontent.com/r/example
			Claude             | none                | true  | https://claude.ai/api/mcp/auth_callback
			Claude Code        | none                | true  | http://localhost:3118/callback
			Le Chat            | client_secret_basic | true  | https://callback.mistral.ai/v1/integrations_auth/oauth2_callback
			""")
	void providersConnect(String name, String authMethod, boolean sendsResource, String redirectUri) {
		JsonNode app = json(registered("""
				{"client_name": "%s", "redirect_uris": ["%s"], "grant_types": ["authorization_code", "refresh_token"], \
				"response_types": ["code"], "token_endpoint_auth_method": "%s", "application_type": "web", \
				"client_uri": "https://example.org", "logo_uri": "https://example.org/logo.png", "scope": "diary"}"""
			.formatted(name, redirectUri, authMethod)));
		String clientId = app.path("client_id").asString();
		Map<String, String> request = with(authorization(clientId, redirectUri), "resource",
				sendsResource ? RESOURCE : null);

		Map<String, String> answer = answer(allow(requestId(request)), redirectUri);
		assertThat(answer.keySet()).containsExactly("code", "state", "iss");
		assertThat(answer).containsEntry("state", "example state&1").containsEntry("iss", ISSUER);

		Map<String, String> exchange = with(exchange(clientId, redirectUri, answer.get("code")), "resource",
				sendsResource ? RESOURCE : null);
		String secret = app.path("client_secret").asString(null);
		assertThat(secret == null).isEqualTo(authMethod.equals("none"));
		HttpResponse<String> response = switch (authMethod) {
			case "none" -> token(exchange);
			case "client_secret_post" -> token(with(exchange, "client_secret", secret));
			default -> send(withForm(request(TOKEN), form(with(exchange, "client_id", null))).header("Authorization",
					basic(clientId, secret)));
		};

		assertThat(mcp(accessToken(response)).statusCode()).isEqualTo(200);
	}

	/** Google names these for Gemini, and an app has to register all of them at once. */
	@Test
	void geminiConnectsWithEachOfItsSixAddresses() {
		List<String> addresses = new ArrayList<>();
		for (String host : List.of("oauth-redirect", "oauth-redirect-sandbox", "oauth-redirect-test")) {
			for (String path : List.of("r", "a")) {
				addresses.add("https://" + host + ".googleusercontent.com/" + path
						+ "/user_bound_custom-mcp-1-sammich_example_com");
			}
		}
		JsonNode app = json(registered("""
				{"client_name": "Gemini", "redirect_uris": ["%s"], "token_endpoint_auth_method": "client_secret_post"}"""
			.formatted(String.join("\", \"", addresses))));
		String clientId = app.path("client_id").asString();
		assertThat(app.path("redirect_uris").size()).isEqualTo(6);

		for (String address : addresses) {
			Map<String, String> request = with(authorization(clientId, address), "resource", null);
			String code = answer(allow(requestId(request)), address).get("code");
			Map<String, String> exchange = with(exchange(clientId, address, code), "resource", null);
			String token = accessToken(token(with(exchange, "client_secret", app.path("client_secret").asString())));
			assertThat(mcp(token).statusCode()).as(address).isEqualTo(200);
		}
	}

	@Test
	void appRegistersUpToTenAddresses() {
		List<String> addresses = new ArrayList<>();
		for (int i = 1; i <= 10; i++) {
			addresses.add("https://app.example.org/" + i);
		}
		String metadata = "{\"redirect_uris\": [\"%s\"], \"token_endpoint_auth_method\": \"none\"}";
		String clientId = json(registered(metadata.formatted(String.join("\", \"", addresses)))).path("client_id")
			.asString();
		requestId(authorization(clientId, "https://app.example.org/10"));

		addresses.add("https://app.example.org/11");
		assertOAuthError(post(REGISTER, metadata.formatted(String.join("\", \"", addresses))), 400,
				"invalid_redirect_uri");
		assertThat(count("oauth_app")).isEqualTo(1);
	}

	static String basic(String id, String secret) {
		return "Basic " + Base64.getEncoder()
			.encodeToString((encode(id) + ":" + encode(secret)).getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void registrationTellsWhatWasRegistered() {
		HttpResponse<String> open = registered("""
				{"client_name": " Example App ", "redirect_uris": ["%s"], "token_endpoint_auth_method": "none"}"""
			.formatted(REDIRECT));
		HttpResponse<String> confidential = registered("{\"redirect_uris\": [\"" + REDIRECT + "\"]}");

		assertThat(open.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
		assertThat(open.body()).matches("""
				\\{"client_id":"[0-9a-f-]{36}","client_id_issued_at":1798569720,"client_name":"Example App",\
				"redirect_uris":\\["https://app.example.org/callback"],"grant_types":\\["authorization_code"],\
				"response_types":\\["code"],"token_endpoint_auth_method":"none","scope":"diary"}""");
		assertThat(json(confidential).path("client_secret").asString()).matches("[A-Za-z0-9_-]{43}");
		assertThat(json(confidential).path("client_secret_expires_at").intValue()).isZero();
		assertThat(json(confidential).path("token_endpoint_auth_method").asString()).isEqualTo("client_secret_basic");
		assertThat(json(confidential).has("client_name")).isFalse();
	}

	@Test
	void ownerSeesWhatIsAskedFor() {
		String id = requestId(authorization(register("https://APP.example.org:8443/callback?x=1"),
				"https://APP.example.org:8443/callback?x=1"));

		HttpResponse<String> response = send(
				session(CONNECTIONS + id, credential(TokenKind.SESSION)).GET());

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("""
				{"id":"%s","name":"Example App","host":"app.example.org","thisDevice":false,"scope":"diary",\
				"expiresAt":"2026-12-29T18:52:00Z"}""".formatted(id));
	}

	@Test
	void appWithoutNameOnThisDevice() {
		String clientId = json(registered("""
				{"redirect_uris": ["http://127.0.0.1/callback"], "token_endpoint_auth_method": "none"}"""))
			.path("client_id")
			.asString();
		String id = requestId(authorization(clientId, "http://127.0.0.1:50123/callback"));

		JsonNode connection = json(send(session(CONNECTIONS + id, credential(TokenKind.SESSION)).GET()));

		assertThat(connection.path("name").isNull()).isTrue();
		assertThat(connection.path("host").asString()).isEqualTo("127.0.0.1");
		assertThat(connection.path("thisDevice").booleanValue()).isTrue();
	}

	/** The port of the registration does not matter, but the code belongs to the one of the request. */
	@Test
	void programsOnDeviceUseAnyPort() {
		String clientId = register("http://localhost:3118/callback");
		String redirectUri = "http://localhost:61234/callback";
		String code = code(clientId, redirectUri);

		assertOAuthError(token(exchange(clientId, "http://localhost:3118/callback", code)), 400, "invalid_grant");
		accessToken(token(exchange(clientId, redirectUri, code)));
	}

	@Test
	void answerKeepsQueryOfAddress() {
		String redirectUri = REDIRECT + "?tenant=1";
		String location = allow(requestId(authorization(register(redirectUri), redirectUri)));

		assertThat(location).startsWith(redirectUri + "&code=").endsWith("&state=example+state%261&iss=https%3A%2F%2Fsammich.example.com");
	}

	@Test
	void requestWithoutStateIsAnsweredWithoutState() {
		String clientId = register(REDIRECT);
		Map<String, String> request = with(authorization(clientId, REDIRECT), "state", null);

		assertThat(answer(allow(requestId(request)), REDIRECT).keySet()).containsExactly("code", "iss");
		assertThat(answer(location(authorize(with(request, "code_challenge", null))), REDIRECT).keySet())
			.containsExactly("error", "error_description", "iss");
	}

	/** The standard allows that a server gives less than was asked for, if it says so. */
	@ParameterizedTest
	@ValueSource(strings = { "", "diary", "diary offline_access", "openid profile email" })
	void scopeIsAlwaysTheDiary(String scope) {
		String clientId = register(REDIRECT);
		String code = answer(allow(requestId(with(authorization(clientId, REDIRECT), "scope", scope))), REDIRECT)
			.get("code");

		assertThat(json(token(exchange(clientId, REDIRECT, code))).path("scope").asString()).isEqualTo("diary");
	}

	@Test
	void ownerRefuses() {
		String id = requestId(authorization(register(REDIRECT), REDIRECT));

		HttpResponse<String> response = decide(id, false);

		assertThat(response.statusCode()).isEqualTo(200);
		Map<String, String> answer = answer(json(response).path("redirectTo").asString(), REDIRECT);
		assertThat(answer.keySet()).containsExactly("error", "error_description", "state", "iss");
		assertThat(answer).containsEntry("error", "access_denied")
			.containsEntry("state", "example state&1")
			.containsEntry("iss", ISSUER);
		assertThat(count("oauth_code")).isZero();
		assertProblem(decide(id, true), 404, "NOT_FOUND");
	}

	@Test
	void tokenIsListedLimitedAndCanBeRevoked() {
		String clientId = register(REDIRECT);
		HttpResponse<String> response = token(exchange(clientId, REDIRECT, code(clientId, REDIRECT)));
		String token = accessToken(response);
		assertThat(response.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
		assertThat(json(response).propertyNames()).containsExactly("access_token", "token_type", "expires_in", "scope");
		assertThat(json(response).path("token_type").asString()).isEqualTo("Bearer");
		assertThat(json(response).path("expires_in").intValue()).isEqualTo(31_536_000);

		// The same as a token entered by hand, and not more.
		assertThat(mcp(token).statusCode()).isEqualTo(200);
		for (String path : List.of(TODAY, TOKENS, "/api/v1/products", CONNECTIONS + UNKNOWN_ID)) {
			assertProblem(send(bearer(path, token).GET()), 403, "FORBIDDEN");
		}

		String session = credential(TokenKind.SESSION);
		JsonNode listed = null;
		for (JsonNode entry : json(send(session(TOKENS, session).GET())).path("tokens")) {
			listed = entry.path("kind").asString().equals("ASSISTANT") ? entry : listed;
		}
		assertThat(listed.path("label").asString()).isEqualTo("Example App (app.example.org)");
		assertThat(listed.path("expiresAt").asString()).isEqualTo("2027-12-29T18:42:00Z");

		assertThat(send(session(TOKENS + "/" + listed.path("id").asString(), session).DELETE()).statusCode())
			.isEqualTo(204);
		HttpResponse<String> revoked = mcp(token);
		assertProblem(revoked, 401, "UNAUTHORIZED");
		assertThat(revoked.headers().allValues("WWW-Authenticate")).containsExactly(CHALLENGE_401);
	}

	@Test
	void tokenEndsAfterOneYearAndAppConnectsAgain() {
		String clientId = register(REDIRECT);
		String token = accessToken(token(exchange(clientId, REDIRECT, code(clientId, REDIRECT))));

		this.clock.set("2027-12-29T18:41:59Z");
		assertThat(mcp(token).statusCode()).isEqualTo(200);
		this.clock.set("2027-12-29T18:42:00Z");
		assertProblem(mcp(token), 401, "UNAUTHORIZED");

		assertThat(mcp(accessToken(token(exchange(clientId, REDIRECT, code(clientId, REDIRECT))))).statusCode())
			.isEqualTo(200);
	}

	@Test
	void onlyHashesAreStored() {
		JsonNode app = json(registered("{\"redirect_uris\": [\"" + REDIRECT + "\"]}"));
		String clientId = app.path("client_id").asString();
		String secret = app.path("client_secret").asString();
		String code = code(clientId, REDIRECT);
		String token = accessToken(token(with(exchange(clientId, REDIRECT, code), "client_secret", secret)));

		String stored = this.jdbcTemplate.queryForList("""
				SELECT oauth_app::text FROM oauth_app UNION ALL SELECT oauth_code::text FROM oauth_code
				UNION ALL SELECT access_token::text FROM access_token""", String.class).toString();

		assertThat(stored).contains(Secrets.hash(secret), Secrets.hash(code), Secrets.hash(token))
			.doesNotContain(secret, code, token);
	}

	@Test
	void simultaneousExchangesGiveOneToken() throws Exception {
		String clientId = register(REDIRECT);
		for (int round = 0; round < 5; round++) {
			int before = appTokens();
			Map<String, String> exchange = exchange(clientId, REDIRECT, code(clientId, REDIRECT));

			List<HttpResponse<String>> responses = simultaneously(2, () -> token(exchange));

			assertThat(responses).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(200, 400);
			assertThat(appTokens()).isEqualTo(before + 1);
			// The other one was a second use.
			for (HttpResponse<String> response : responses) {
				if (response.statusCode() == 200) {
					assertProblem(mcp(accessToken(response)), 401, "UNAUTHORIZED");
				}
			}
		}
	}

	@Test
	void simultaneousDecisionsGiveOneCode() throws Exception {
		String id = requestId(authorization(register(REDIRECT), REDIRECT));

		assertThat(simultaneously(4, () -> decide(id, true))).extracting(HttpResponse::statusCode)
			.containsExactlyInAnyOrder(200, 404, 404, 404);
		assertThat(count("oauth_code")).isEqualTo(1);
	}

	private static List<HttpResponse<String>> simultaneously(int count,
			Supplier<HttpResponse<String>> request) throws Exception {
		CountDownLatch start = new CountDownLatch(1);
		try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			List<Future<HttpResponse<String>>> futures = new ArrayList<>();
			for (int i = 0; i < count; i++) {
				futures.add(executor.submit(() -> {
					start.await();
					return request.get();
				}));
			}
			start.countDown();
			List<HttpResponse<String>> responses = new ArrayList<>();
			for (Future<HttpResponse<String>> future : futures) {
				responses.add(future.get());
			}
			return responses;
		}
	}

	@Test
	void labelKeepsHost() {
		Map<String, String> labels = new LinkedHashMap<>();
		labels.put("x".repeat(100), "x".repeat(81) + "… (app.example.org)");
		labels.put("🥪".repeat(100), "🥪".repeat(81) + "… (app.example.org)");
		labels.put("Example (claude.ai)", "Example (claude.ai) (app.example.org)");

		labels.forEach((name, label) -> assertThat(OAuthConnections.label(name, REDIRECT)).isEqualTo(label));
		assertThat(OAuthConnections.label(null, REDIRECT)).isEqualTo("app.example.org");
		assertThat(OAuthConnections.label("Example", "https://" + "a.".repeat(100) + "example.org/")).hasSize(100)
			.startsWith("…")
			.endsWith(".a.example.org");
	}

	/** Apps get these errors in the format of the standard too. */
	@Test
	void endpointsNeedTheirContentType() {
		assertOAuthError(post(TOKEN, "{}"), 400, "invalid_request");
		assertOAuthError(send(request(TOKEN).POST(BodyPublishers.noBody())), 400, "invalid_request");
		assertOAuthError(send(withForm(request(REGISTER), "redirect_uris=" + REDIRECT)), 400, "invalid_client_metadata");
	}

}
