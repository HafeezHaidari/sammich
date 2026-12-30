package sammich.auth;

import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** Base for tests of OAuth. The tests themselves are the trusted proxy in front of the public address. */
@TestPropertySource(properties = { "SAMMICH_TRUSTED_PROXIES=127.0.0.1, ::1",
		"SAMMICH_PUBLIC_URL=https://sammich.example.com" })
abstract class OAuthTests extends AuthTests {

	static final String ISSUER = "https://sammich.example.com";

	static final String RESOURCE = ISSUER + "/mcp";

	static final String REGISTER = "/oauth/register";

	static final String AUTHORIZE = "/oauth/authorize";

	static final String TOKEN = "/oauth/token";

	static final String CONNECTIONS = "/api/v1/connections/";

	static final String CHALLENGE_401 = "Bearer resource_metadata=\"" + ISSUER
			+ "/.well-known/oauth-protected-resource/mcp\", scope=\"diary\"";

	static final String REDIRECT = "https://app.example.org/callback";

	static final String VERIFIER = "example-verifier-0123456789-ABCDEFGHIJKLMNOP~._";

	static final String PING = "{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"ping\"}";

	@Autowired
	OAuthApps apps;

	@BeforeEach
	void emptyOAuthTables() {
		this.jdbcTemplate.execute("TRUNCATE oauth_code, oauth_request, oauth_app");
		this.apps.forgetRegistrations();
	}

	static String challenge(String verifier) {
		return Base64.getUrlEncoder().withoutPadding().encodeToString(Sha256.hash(verifier));
	}

	static String form(Map<String, String> parameters) {
		return parameters.entrySet()
			.stream()
			.map((parameter) -> encode(parameter.getKey()) + "=" + encode(parameter.getValue()))
			.collect(Collectors.joining("&"));
	}

	static Map<String, String> with(Map<String, String> parameters, String name, String value) {
		Map<String, String> copy = new LinkedHashMap<>(parameters);
		if (value == null) {
			copy.remove(name);
		}
		else {
			copy.put(name, value);
		}
		return copy;
	}

	/** Registers an app without a secret, and returns its ID. */
	String register(String redirectUri) {
		return json(registered("""
				{"client_name": "Example App", "redirect_uris": ["%s"], "token_endpoint_auth_method": "none"}"""
			.formatted(redirectUri))).path("client_id").asString();
	}

	HttpResponse<String> registered(String metadata) {
		HttpResponse<String> response = post(REGISTER, metadata);
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		return response;
	}

	static Map<String, String> authorization(String clientId, String redirectUri) {
		Map<String, String> parameters = new LinkedHashMap<>();
		parameters.put("response_type", "code");
		parameters.put("client_id", clientId);
		parameters.put("redirect_uri", redirectUri);
		parameters.put("state", "example state&1");
		parameters.put("code_challenge", challenge(VERIFIER));
		parameters.put("code_challenge_method", "S256");
		parameters.put("scope", "diary");
		parameters.put("resource", RESOURCE);
		return parameters;
	}

	HttpResponse<String> authorize(Map<String, String> parameters) {
		return get(AUTHORIZE + "?" + form(parameters));
	}

	/** Sends a valid request and returns its ID. */
	String requestId(Map<String, String> parameters) {
		return requestIdOf(authorize(parameters));
	}

	static String requestIdOf(HttpResponse<String> response) {
		String location = location(response);
		assertThat(location).startsWith(ISSUER + "/connect?request=");
		return location.substring((ISSUER + "/connect?request=").length());
	}

	static String location(HttpResponse<String> response) {
		assertThat(response.statusCode()).as(response.body()).isEqualTo(302);
		assertThat(response.headers().allValues("Location")).hasSize(1);
		return response.headers().firstValue("Location").orElseThrow();
	}

	HttpResponse<String> decide(String requestId, boolean allow) {
		return send(withJson(session(CONNECTIONS + requestId, credential(TokenKind.SESSION)), "POST",
				"{\"allow\": " + allow + "}"));
	}

	/** Agrees as the owner and returns the address for the browser. */
	String allow(String requestId) {
		HttpResponse<String> response = decide(requestId, true);
		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		JsonNode body = json(response);
		assertThat(body.propertyNames()).containsExactly("redirectTo");
		return body.path("redirectTo").asString();
	}

	/** Returns the decoded parameters of the answer to an app, whose address has none itself. */
	static Map<String, String> answer(String location, String redirectUri) {
		assertThat(location).startsWith(redirectUri + "?");
		Map<String, String> parameters = new LinkedHashMap<>();
		for (String pair : URI.create(location).getRawQuery().split("&")) {
			String[] parts = pair.split("=", 2);
			assertThat(parameters.put(parts[0], URLDecoder.decode(parts[1], StandardCharsets.UTF_8))).isNull();
		}
		return parameters;
	}

	/** Goes the whole way up to the code. */
	String code(String clientId, String redirectUri) {
		return answer(allow(requestId(authorization(clientId, redirectUri))), redirectUri).get("code");
	}

	static Map<String, String> exchange(String clientId, String redirectUri, String code) {
		Map<String, String> parameters = new LinkedHashMap<>();
		parameters.put("grant_type", "authorization_code");
		parameters.put("code", code);
		parameters.put("redirect_uri", redirectUri);
		parameters.put("client_id", clientId);
		parameters.put("code_verifier", VERIFIER);
		parameters.put("resource", RESOURCE);
		return parameters;
	}

	static HttpRequest.Builder withForm(HttpRequest.Builder request, String body) {
		return request.header("Content-Type", "application/x-www-form-urlencoded").POST(BodyPublishers.ofString(body));
	}

	HttpResponse<String> token(Map<String, String> parameters) {
		return send(withForm(request(TOKEN), form(parameters)));
	}

	String accessToken(HttpResponse<String> response) {
		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		return json(response).path("access_token").asString();
	}

	HttpResponse<String> mcp(String token) {
		return send(withJson(bearer("/mcp", token), "POST", PING));
	}

	/** Checks an error in the format of the standard. */
	void assertOAuthError(HttpResponse<String> response, int status, String error) {
		assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
		assertThat(response.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
		assertThat(response.headers().firstValue("Location")).isEmpty();
		assertThat(json(response).propertyNames()).containsExactly("error", "error_description");
		assertThat(json(response).path("error").asString()).isEqualTo(error);
		assertThat(response.body()).doesNotContain("Exception", "sammich.", "org.", "java.", "SQL");
	}

	/** Checks that nobody is redirected. */
	void assertRefused(HttpResponse<String> response) {
		assertProblem(response, 400, "VALIDATION_FAILED");
		assertThat(response.headers().firstValue("Location")).isEmpty();
	}

	int count(String table) {
		return this.jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
	}

	int appTokens() {
		return count("access_token WHERE kind = 'ASSISTANT'");
	}

}
