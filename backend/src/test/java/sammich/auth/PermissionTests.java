package sammich.auth;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;
import org.springframework.web.servlet.function.support.RouterFunctionMapping;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class PermissionTests extends AuthTests {

	private static final String PRODUCT = """
			{"name": "%s", "basis": "G", "kcal": 63, "protein": 11, "carbs": 4, "fat": 0.2}""";

	private static final String MEAL = """
			{"idempotencyKey": "example-key-1", "items": [{"estimate": {"description": "Banana", "kcal": 105, \
			"protein": 1.3, "carbs": 27, "fat": 0.4}}]}""";

	/**
	 * The REST table of docs/ARCHITECTURE.md. Columns: method, path, body, then the status without a
	 * credential, with an invalid one, and with ASSISTANT, SHORTCUT, WIDGET and SESSION.
	 */
	private static final String TABLE = """
			GET    /api/v1/summary/today      -         401 401  403 200 200 200
			GET    /api/v1/days/2026-12-29    -         401 401  403 403 403 200
			GET    /api/v1/days?from=2026-12-28&to=2026-12-29 - 401 401  403 403 403 200
			POST   /api/v1/meals              meal      401 401  403 201 403 201
			PATCH  /api/v1/entries/{entry}    time      401 401  403 403 403 200
			DELETE /api/v1/entries/{entry}    -         401 401  403 403 403 200
			GET    /api/v1/products           -         401 401  403 200 403 200
			GET    /api/v1/products/{product} -         401 401  403 200 403 200
			POST   /api/v1/products           product   401 401  403 403 403 201
			PUT    /api/v1/products/{product} product   401 401  403 403 403 200
			GET    /api/v1/targets            -         401 401  403 403 403 200
			PUT    /api/v1/targets            targets   401 401  403 403 403 200
			GET    /api/v1/targets/history    -         401 401  403 403 403 200
			DELETE /api/v1/targets/2026-12-30 -         401 401  403 403 403 204
			POST   /api/v1/auth/login         password  200 200  200 200 200 200
			POST   /api/v1/auth/logout        -         401 401  403 403 403 204
			GET    /api/v1/tokens             -         401 401  403 403 403 200
			POST   /api/v1/tokens             token     401 401  403 403 403 201
			DELETE /api/v1/tokens/{token}     -         401 401  403 403 403 204
			GET    /api/v1/connections/{id}   -         401 401  403 403 403 404
			POST   /api/v1/connections/{id}   allow     401 401  403 403 403 404
			""";

	/** Mappings that need no credential: logging in, and OAuth of apps. The error page answers 404 when it is requested directly. */
	private static final Set<String> OPEN_MAPPINGS = Set.of("POST /api/v1/auth/login", "GET /error", "HEAD /error",
			"GET /.well-known/oauth-protected-resource", "GET /.well-known/oauth-protected-resource/mcp",
			"GET /.well-known/oauth-authorization-server", "POST /oauth/register", "GET /oauth/authorize",
			"POST /oauth/token");

	@Autowired
	private RequestMappingHandlerMapping requestMappingHandlerMapping;

	@Autowired
	private RouterFunctionMapping routerFunctionMapping;

	static Stream<String> endpoints() {
		return TABLE.lines();
	}

	@ParameterizedTest
	@MethodSource("endpoints")
	void onlyDocumentedKindsMayUseEndpoint(String line) {
		String[] columns = line.split(" +");
		Map<String, Integer> expected = new LinkedHashMap<>();
		Map<String, Integer> actual = new LinkedHashMap<>();
		List<String> callers = List.of("none", "invalid", "ASSISTANT", "SHORTCUT", "WIDGET", "SESSION");
		for (int i = 0; i < callers.size(); i++) {
			expected.put(callers.get(i), Integer.valueOf(columns[i + 3]));
			actual.put(callers.get(i), call(columns[0], columns[1], columns[2], callers.get(i)));
		}

		assertThat(actual).isEqualTo(expected);
	}

	/** Every call gets its own data, because some endpoints change or delete it. */
	private int call(String method, String path, String body, String caller) {
		emptyTablesAgain();
		String product = UUID.randomUUID().toString();
		this.jdbcTemplate.update("""
				INSERT INTO product (id, name, basis, kcal, protein, carbs, fat, created_at, updated_at)
				VALUES (?::uuid, 'Skyr Natur', 'G', 63, 11, 4, 0.2, now(), now())""", product);
		insertTargets("2026-12-30", "2200", null, null, null);
		String target = path.replace("{product}", product)
			.replace("{id}", UNKNOWN_ID)
			.replace("{entry}", insertEstimate("2026-12-29", "2026-12-29T12:00:00Z", "1", "1", "1", "1").toString())
			.replace("{token}",
					this.tokens.create(new TokenInput(TokenKind.WIDGET, "Other")).accessToken().id().toString());
		HttpRequest.Builder request = switch (caller) {
			case "none" -> request(target);
			case "invalid" -> bearer(target, UNKNOWN_TOKEN);
			case "SESSION" -> session(target, credential(TokenKind.SESSION));
			default -> bearer(target, credential(TokenKind.valueOf(caller)));
		};
		String json = switch (body) {
			case "meal" -> MEAL;
			case "time" -> "{\"eatenAt\": \"2026-12-29T13:00:00Z\"}";
			case "product" -> PRODUCT.formatted("Example Product");
			case "targets" -> "{\"kcal\": 2200}";
			case "token" -> "{\"kind\": \"WIDGET\", \"label\": \"iPhone widget\"}";
			case "allow" -> "{\"allow\": true}";
			case "password" -> this.passwordBody();
			default -> "";
		};
		HttpResponse<String> response = send(
				json.isEmpty() ? request.method(method, HttpRequest.BodyPublishers.noBody()) : withJson(request, method, json));
		if (response.statusCode() == 401) {
			assertUnauthorized(response);
		}
		if (response.statusCode() == 403) {
			assertProblem(response, 403, "FORBIDDEN");
		}
		return response.statusCode();
	}

	private void emptyTablesAgain() {
		this.jdbcTemplate.execute("TRUNCATE meal_entry, meal_log, product, targets, access_token");
	}

	private String passwordBody() {
		return "{\"password\": \"" + OWNER_PASSWORD.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}";
	}

	/** Fails for a mapping that is added later and can be reached without a credential. */
	@Test
	void everyMappingNeedsCredentialUnlessListed() {
		Set<String> mappings = new TreeSet<>();
		for (RequestMappingInfo mapping : this.requestMappingHandlerMapping.getHandlerMethods().keySet()) {
			Set<RequestMethod> methods = mapping.getMethodsCondition().getMethods();
			for (RequestMethod method : methods.isEmpty() ? Set.of(RequestMethod.values()) : methods) {
				for (String path : mapping.getPatternValues()) {
					// Tomcat itself answers TRACE with 405 and never passes it on.
					if (method != RequestMethod.TRACE) {
						mappings.add(method + " " + path);
					}
				}
			}
		}

		mappings.addAll(RouterMappings.of(this.routerFunctionMapping.getRouterFunction()));

		assertThat(openMappings(mappings)).isEqualTo(new TreeSet<>(OPEN_MAPPINGS));
		assertThat(mappings)
			.contains("GET /api/v1/summary/today", "DELETE /api/v1/tokens/{id}", "POST /mcp", "GET /mcp", "DELETE /mcp")
			.hasSizeGreaterThan(18);
	}

	/** Proves that the test above would notice a router function that needs no credential. */
	@Test
	void unprotectedRouterFunctionIsNoticed() {
		RouterFunction<ServerResponse> router = RouterFunctions.route()
			.add(this.routerFunctionMapping.getRouterFunction())
			.GET("/unprotected/{id}", (request) -> ServerResponse.ok().build())
			.path("/api/v1", (nested) -> nested.POST("/protected", (request) -> ServerResponse.ok().build())
				.POST("/auth/login", (request) -> ServerResponse.ok().build()))
			.build();

		assertThat(openMappings(RouterMappings.of(router))).containsExactly("GET /unprotected/{id}",
				"POST /api/v1/auth/login");
	}

	/** Router functions with conditions that the test cannot turn into requests must not be skipped. */
	@Test
	void unknownConditionOfRouterFunctionIsNoticed() {
		RouterFunction<ServerResponse> router = RouterFunctions.route()
			.route((request) -> true, (request) -> ServerResponse.ok().build())
			.build();

		assertThatIllegalStateException().isThrownBy(() -> RouterMappings.of(router));
	}

	/** Requests every mapping without a credential, and returns those that do not answer 401. */
	private Set<String> openMappings(Set<String> mappings) {
		Set<String> open = new TreeSet<>();
		for (String mapping : mappings) {
			String[] parts = mapping.split(" ");
			int status = send(request(parts[1].replaceAll("\\{[^}]*}", UNKNOWN_ID)).method(parts[0],
					HttpRequest.BodyPublishers.noBody()))
				.statusCode();
			if (status != 401) {
				open.add(mapping);
			}
		}
		return open;
	}

	@Test
	void sameAnswerWithoutCredentialWhateverIsRequested() {
		String product = createProductDirectly();
		List<HttpResponse<String>> responses = List.of(get("/api/v1/products/" + product),
				get("/api/v1/products/" + UNKNOWN_ID), get("/api/v1/products/not-a-uuid"), get("/api/v1/unknown"),
				get("/api"), get("/api/v2"), delete("/api/v1/products"), get(LOGIN), post("/api/v1/products", "{"),
				post("/api/v1/products", "{}"), get("/api/v1/products/"), get("/api/v1/products?limit=x"),
				get("/%61pi/v1/products"), get("/api/v1//products"), get("/api/v1/products;x=1"), get("/api/%2e%2e/x"),
				send(request("/api/v1/products").method("PROPFIND", HttpRequest.BodyPublishers.noBody())),
				send(request("/api/v1/products").method("OPTIONS", HttpRequest.BodyPublishers.noBody())),
				send(request("/api/v1/meals").header("Accept", "text/html").GET()), get("/mcp"), post("/mcp", "{}"),
				get("/mcp/x"), bearerGet("/api/v1/products/" + product), bearerGet("/api/v1/unknown"));

		for (HttpResponse<String> response : responses) {
			assertUnauthorized(response);
			assertThat(withoutPath(response)).isEqualTo(withoutPath(responses.getFirst()));
		}
	}

	private HttpResponse<String> bearerGet(String path) {
		return send(bearer(path, UNKNOWN_TOKEN).GET());
	}

	private String createProductDirectly() {
		String id = UUID.randomUUID().toString();
		this.jdbcTemplate.update("""
				INSERT INTO product (id, name, basis, kcal, protein, carbs, fat, created_at, updated_at)
				VALUES (?::uuid, 'Skyr Natur', 'G', 63, 11, 4, 0.2, now(), now())""", id);
		return id;
	}

	/** The error format repeats the requested path in "instance". Everything else must be equal. */
	private static String withoutPath(HttpResponse<String> response) {
		return response.body().replaceAll("\"instance\":\"[^\"]*\"", "");
	}

	@ParameterizedTest
	@EnumSource(TokenKind.class)
	void unlistedRequestsAreForbiddenForEveryone(TokenKind kind) {
		String token = credential(kind);
		for (String request : List.of("GET /api", "GET /api/v1/unknown", "GET /api/v2/products", "GET /api/v1/products/",
				"DELETE /api/v1/products", "PROPFIND /api/v1/products", "OPTIONS /api/v1/products", "GET " + LOGIN,
				"POST /unknown", "DELETE /", "POST /error")) {
			String[] parts = request.split(" ");
			HttpRequest.Builder builder = (kind == TokenKind.SESSION) ? session(parts[1], token)
					: bearer(parts[1], token);
			assertProblem(send(builder.method(parts[0], HttpRequest.BodyPublishers.noBody())), 403, "FORBIDDEN");
		}
	}

	@Test
	void forbiddenComesBeforeAnythingElse() {
		String widget = credential(TokenKind.WIDGET);

		assertProblem(send(bearer("/api/v1/products/" + UNKNOWN_ID, widget).GET()), 403, "FORBIDDEN");
		assertProblem(send(bearer("/api/v1/products/x", widget).GET()), 403, "FORBIDDEN");
		assertProblem(send(withJson(bearer("/api/v1/products", widget), "POST", "{")), 403, "FORBIDDEN");
		assertProblem(send(bearer("/api/v1/products", widget).method("POST", HttpRequest.BodyPublishers.noBody())), 403,
				"FORBIDDEN");
	}

	/** The body is announced but never sent, so an answer proves that nobody waited for it. */
	@ParameterizedTest
	@ValueSource(strings = { "application/json", "application/x-www-form-urlencoded", "multipart/form-data; boundary=x" })
	void answersBeforeReadingBody(String contentType) throws Exception {
		String widget = credential(TokenKind.WIDGET);
		for (String method : List.of("POST", "PUT", "PATCH", "DELETE")) {
			String request = method + " /api/v1/products HTTP/1.1\r\nHost: localhost\r\nContent-Type: " + contentType
					+ "\r\nContent-Length: 1000\r\n";

			assertThat(raw(request + "\r\n")).startsWith("HTTP/1.1 401");
			assertThat(raw(request + "Authorization: Bearer " + widget + "\r\n\r\n")).startsWith("HTTP/1.1 403");
		}
	}

	@Test
	void headHasPermissionsOfGet() {
		HttpRequest.BodyPublisher none = HttpRequest.BodyPublishers.noBody();

		assertThat(send(request(TODAY).method("HEAD", none)).statusCode()).isEqualTo(401);
		assertThat(send(bearer(TODAY, credential(TokenKind.WIDGET)).method("HEAD", none)).statusCode()).isEqualTo(200);
		assertThat(send(bearer(TODAY, credential(TokenKind.ASSISTANT)).method("HEAD", none)).statusCode()).isEqualTo(403);
	}

	@Test
	void mcpAcceptsOnlyAssistant() {
		for (TokenKind kind : List.of(TokenKind.SHORTCUT, TokenKind.WIDGET)) {
			assertProblem(send(withJson(bearer("/mcp", credential(kind)), "POST", "{}")), 403, "FORBIDDEN");
		}
		assertProblem(send(withJson(session("/mcp", credential(TokenKind.SESSION)), "POST", "{}")), 403, "FORBIDDEN");
		// Allowed, but the body is not a message.
		assertProblem(send(withJson(bearer("/mcp", credential(TokenKind.ASSISTANT)), "POST", "{}")), 400,
				"VALIDATION_FAILED");
	}

	@Test
	void outsideOfApiOnlyReadingIsOpen() {
		assertProblem(get("/"), 404, "NOT_FOUND");
		assertProblem(bearerGet("/index.html"), 404, "NOT_FOUND");
		assertUnauthorized(post("/", "{}"));
		assertUnauthorized(post("/error", "{}"));
		assertUnauthorized(delete("/index.html"));
	}

	@Test
	void malformedPathWithCredentialIsBadRequest() {
		assertProblem(send(bearer("/api/v1//products", credential(TokenKind.SHORTCUT)).GET()), 400,
				"VALIDATION_FAILED");
	}

	@Test
	void hasNothingElseFromSpringSecurity() {
		for (String path : List.of("/login", "/logout", "/default-ui.css")) {
			assertProblem(get(path), 404, "NOT_FOUND");
		}
		HttpResponse<String> basic = send(request(TODAY).header("Authorization", "Basic dXNlcjpwYXNzd29yZA==").GET());
		assertUnauthorized(basic);
		HttpResponse<String> valid = send(bearer(TODAY, credential(TokenKind.WIDGET)).GET());
		assertThat(valid.statusCode()).isEqualTo(200);
		assertThat(valid.headers().firstValue("Set-Cookie")).isEmpty();
		assertThat(valid.headers().firstValue("Cache-Control")).hasValueSatisfying(
				(value) -> assertThat(value).contains("no-store"));
	}

}
