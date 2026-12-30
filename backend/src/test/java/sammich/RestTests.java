package sammich;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.RequestMatcher;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import sammich.auth.Credential;
import sammich.auth.TestRateLimiter;
import sammich.auth.TokenKind;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Base for REST tests. They send real HTTP requests to the application with a PostgreSQL
 * container. The tables are emptied before each test.
 * <p>
 * By default, every request counts as authenticated and allowed, without a stored token. This needs
 * no query and also covers requests that cannot exist with real permissions, for example unknown
 * paths. Tests of the real rules set {@link #REAL_SECURITY}.
 */
@Import({ TestcontainersConfiguration.class, RestTests.AuthenticatedByDefault.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "management.server.port=0")
public abstract class RestTests {

	/** Property for tests in which requests need a real credential. */
	public static final String REAL_SECURITY = "sammich.test.real-security=true";

	protected static final String OWNER_PASSWORD = TestcontainersConfiguration.OWNER_PASSWORD;

	private static HttpClient client;

	public static String ownerPassword() {
		return OWNER_PASSWORD;
	}

	@LocalServerPort
	protected int port;

	@Autowired
	protected JdbcTemplate jdbcTemplate;

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	private ApplicationContext context;

	@BeforeAll
	static void openClient() {
		client = HttpClient.newHttpClient();
	}

	@AfterAll
	static void closeClient() {
		client.close();
	}

	@BeforeEach
	void resetRateLimiter() {
		TestRateLimiter.reset(this.context);
	}

	@BeforeEach
	void emptyTables() {
		this.jdbcTemplate.execute("TRUNCATE meal_entry, meal_log, product, targets, access_token");
	}

	protected HttpResponse<String> get(String path) {
		return send(request(path).GET());
	}

	protected HttpResponse<String> post(String path, String json) {
		return send(request(path).header("Content-Type", "application/json").POST(BodyPublishers.ofString(json)));
	}

	protected HttpResponse<String> put(String path, String json) {
		return send(request(path).header("Content-Type", "application/json").PUT(BodyPublishers.ofString(json)));
	}

	protected HttpResponse<String> patch(String path, String json) {
		return send(request(path).header("Content-Type", "application/json")
			.method("PATCH", BodyPublishers.ofString(json)));
	}

	protected HttpResponse<String> delete(String path) {
		return send(request(path).DELETE());
	}

	protected HttpRequest.Builder request(String path) {
		return HttpRequest.newBuilder(URI.create("http://localhost:" + this.port + path));
	}

	protected HttpResponse<String> send(HttpRequest.Builder request) {
		try {
			return client.send(request.build(), BodyHandlers.ofString());
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(ex);
		}
	}

	protected JsonNode json(HttpResponse<String> response) {
		return this.jsonMapper.readTree(response.body());
	}

	protected static String encode(String queryParameter) {
		return URLEncoder.encode(queryParameter, StandardCharsets.UTF_8);
	}

	/** Stores an estimate with these totals directly in the database, and returns its ID. */
	protected UUID insertEstimate(String localDate, String eatenAt, String kcal, String protein, String carbs,
			String fat) {
		UUID id = UUID.randomUUID();
		this.jdbcTemplate.update("""
				INSERT INTO meal_entry (id, meal_log_id, name, estimated, kcal, protein, carbs, fat, eaten_at,
				    local_date, created_at, updated_at)
				VALUES (?, ?, 'Example Estimate', true, ?::numeric, ?::numeric, ?::numeric, ?::numeric,
				    ?::timestamptz, ?::date, now(), now())""", id, insertMealLog(), kcal, protein, carbs, fat, eatenAt,
				localDate);
		return id;
	}

	protected UUID insertMealLog() {
		UUID id = UUID.randomUUID();
		this.jdbcTemplate.update("INSERT INTO meal_log (id, request_hash, created_at) VALUES (?, ?, now())", id,
				"a".repeat(64));
		return id;
	}

	/** Stores targets directly in the database. Null means not set. */
	protected void insertTargets(String effectiveFrom, String kcal, String protein, String carbs, String fat) {
		this.jdbcTemplate.update(
				"INSERT INTO targets VALUES (?::date, ?::numeric, ?::numeric, ?::numeric, ?::numeric)", effectiveFrom,
				kcal, protein, carbs, fat);
	}

	/** Creates a product through REST and returns its ID. Null for the serving size means unknown. */
	protected UUID createProduct(String name, String basis, String kcal, String protein, String carbs, String fat,
			String servingSize) {
		HttpResponse<String> response = post("/api/v1/products", """
				{"name": "%s", "brand": "Example Dairy", "basis": "%s", "kcal": %s, "protein": %s, "carbs": %s, \
				"fat": %s, "servingSize": %s}""".formatted(name, basis, kcal, protein, carbs, fat, servingSize));
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		return UUID.fromString(json(response).path("product").path("id").asString());
	}

	/** Checks status, content type and code of an error, and returns its body. */
	protected JsonNode assertProblem(HttpResponse<String> response, int status, String code) {
		assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
		assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
		JsonNode problem = json(response);
		assertThat(problem.path("code").asString()).isEqualTo(code);
		assertThat(problem.path("status").intValue()).isEqualTo(status);
		assertThat(response.body()).doesNotContain("Exception", "sammich.", "org.", "java.", "SQL", "insert into");
		return problem;
	}

	/** Checks that a client address is blocked for this many more seconds. */
	protected void assertRateLimited(HttpResponse<String> response, long seconds) {
		assertProblem(response, 429, "RATE_LIMITED");
		assertThat(response.headers().allValues("Retry-After")).containsExactly(String.valueOf(seconds));
		assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
	}

	/** Handles all requests before the application's own filter chain. */
	@TestConfiguration(proxyBeanMethods = false)
	@ConditionalOnProperty(name = "sammich.test.real-security", havingValue = "false", matchIfMissing = true)
	static class AuthenticatedByDefault {

		@Bean
		@Order(Ordered.HIGHEST_PRECEDENCE)
		SecurityFilterChain authenticatedByDefault(HttpSecurity http) {
			return http.securityMatcher((RequestMatcher) (request) -> true)
				.csrf(AbstractHttpConfigurer::disable)
				.anonymous((anonymous) -> anonymous.principal(new Credential(null, TokenKind.SESSION)))
				.authorizeHttpRequests((requests) -> requests.anyRequest().permitAll())
				.build();
		}

	}

}
