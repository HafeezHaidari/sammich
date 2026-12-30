package sammich.dashboard;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.zip.GZIPInputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.test.context.TestPropertySource;

import sammich.RestTests;

import static org.assertj.core.api.Assertions.assertThat;

/** Uses the invented files in src/test/resources/example-dashboard, with the real security rules. */
@TestPropertySource(
		properties = { RestTests.REAL_SECURITY, "sammich.dashboard.location=classpath:/example-dashboard/" })
class DashboardTests extends RestTests {

	private static final String SCRIPT = "/_next/static/chunks/example-0a1b2c.js";

	@LocalManagementPort
	private int managementPort;

	@Test
	void servesPagesWithAndWithoutEnding() {
		assertPage(get("/"), 200, "Example dashboard");
		assertPage(get("/index.html"), 200, "Example dashboard");
		assertPage(get("/?example=1"), 200, "Example dashboard");
		assertPage(get("/example"), 200, "Example page");
		assertPage(get("/example.html"), 200, "Example page");
	}

	@ParameterizedTest
	@ValueSource(strings = { "/", "/unknown", "/icon.svg", SCRIPT, "/_next/static/unknown.js" })
	void allAnswersHaveSecurityHeaders(String path) {
		HttpResponse<String> response = get(path);

		assertThat(response.headers().allValues("X-Content-Type-Options")).containsExactly("nosniff");
		assertThat(response.headers().allValues("Referrer-Policy")).containsExactly("no-referrer");
		assertThat(response.headers().allValues("Permissions-Policy"))
			.containsExactly("camera=(), microphone=(), geolocation=()");
		assertThat(policy(response)).startsWith("default-src 'self'; script-src 'self'")
			.endsWith("; object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'")
			.doesNotContain("unsafe", "http", "*", "data:");
		assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
	}

	@Test
	void onlyInlineScriptsOfThePageAreAllowed() throws Exception {
		assertThat(policy(get("/"))).contains(
				"script-src 'self' " + hash("first(\"ü\")") + " " + hash("second()\n") + ";");
		assertThat(policy(get("/unknown"))).contains("script-src 'self' " + hash("third()") + ";");
		assertThat(policy(get("/example"))).contains("script-src 'self';");
		assertThat(policy(get(SCRIPT))).contains("script-src 'self';");
	}

	@Test
	void filesWithHashAreCachedForAYear() {
		for (String path : List.of(SCRIPT, "/_next/static/chunks/%5Bexample%5D~0a1b2c.css")) {
			HttpResponse<String> response = get(path);

			assertThat(response.statusCode()).isEqualTo(200);
			assertThat(response.headers().allValues("Cache-Control"))
				.containsExactly("public, max-age=31536000, immutable");
			assertThat(response.headers().firstValue("Pragma")).isEmpty();
			assertThat(response.headers().firstValue("Expires")).isEmpty();
		}
	}

	@Test
	void otherFilesAreCheckedBeforeEveryUse() {
		for (String path : List.of("/", "/example", "/icon.svg")) {
			HttpResponse<String> first = get(path);
			String etag = first.headers().firstValue("ETag").orElseThrow();
			HttpResponse<String> unchanged = send(request(path).header("If-None-Match", etag).GET());
			HttpResponse<String> changed = send(request(path).header("If-None-Match", "W/\"other\"").GET());

			assertThat(first.headers().allValues("Cache-Control")).containsExactly("no-cache");
			assertThat(unchanged.statusCode()).isEqualTo(304);
			assertThat(unchanged.body()).isEmpty();
			assertThat(unchanged.headers().allValues("Cache-Control")).containsExactly("no-cache");
			assertThat(policy(unchanged)).isEqualTo(policy(first));
			assertThat(changed.statusCode()).isEqualTo(200);
			assertThat(changed.body()).isEqualTo(first.body());
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "/unknown", "/unknown/path", "/_not-found", "/example/", "/_next", "/_next/static/unknown.js",
			"/actuator/health", "/apiary", "/mcpx", "/login", "/application.yaml" })
	void unknownPathsShowThePageForThem(String path) {
		HttpResponse<String> response = get(path);

		assertPage(response, 404, "Example 404 page");
		assertThat(response.headers().allValues("Cache-Control")).containsExactly("no-cache");
	}

	/** A 304 would tell the browser that the page exists. */
	@Test
	void unknownPathIsNeverUnchanged() {
		String etag = get("/404.html").headers().firstValue("ETag").orElseThrow();

		assertPage(send(request("/unknown").header("If-None-Match", etag).GET()), 404, "Example 404 page");
	}

	@Test
	void headHasNoBody() {
		HttpResponse<String> page = send(request("/").method("HEAD", BodyPublishers.noBody()));
		HttpResponse<String> unknown = send(request("/unknown").method("HEAD", BodyPublishers.noBody()));

		assertThat(page.statusCode()).isEqualTo(200);
		assertThat(page.body()).isEmpty();
		assertThat(policy(page)).isEqualTo(policy(get("/")));
		assertThat(unknown.statusCode()).isEqualTo(404);
	}

	@Test
	void typesOfFiles() {
		assertThat(contentType(get("/"))).isEqualTo("text/html;charset=UTF-8");
		assertThat(contentType(get(SCRIPT))).isEqualTo("text/javascript;charset=UTF-8");
		assertThat(contentType(get("/icon.svg"))).isEqualTo("image/svg+xml");
	}

	@Test
	void compressesFilesButNotTheApi() throws Exception {
		HttpResponse<byte[]> script = getCompressed(SCRIPT);

		assertThat(script.headers().firstValue("Content-Encoding")).hasValue("gzip");
		try (GZIPInputStream content = new GZIPInputStream(new ByteArrayInputStream(script.body()))) {
			assertThat(new String(content.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo(get(SCRIPT).body());
		}
		assertThat(getCompressed("/api/v1/summary/today").headers().firstValue("Content-Encoding")).isEmpty();
	}

	/** An invalid credential is not checked for files, so opening the dashboard with an old cookie is no failure. */
	@Test
	void filesNeedNoCredential() {
		String unknown = "sammich_" + "A".repeat(43);

		assertPage(send(request("/").header("Cookie", "__Host-sammich_session=" + unknown).GET()), 200,
				"Example dashboard");
	}

	@Test
	void apiAndMcpAnswerAsBefore() {
		for (String path : List.of("/api", "/api/", "/api/v1/unknown", "/%61pi/v1/unknown", "/api/v1/summary/today",
				"/mcp", "/mcp/unknown")) {
			HttpResponse<String> response = get(path);

			assertProblem(response, 401, "UNAUTHORIZED");
			assertThat(response.headers().firstValue("Content-Security-Policy")).isEmpty();
			assertThat(response.headers().firstValue("Cache-Control")).hasValueSatisfying(
					(value) -> assertThat(value).contains("no-store"));
		}
		assertProblem(post("/", "{}"), 401, "UNAUTHORIZED");
		assertProblem(delete("/index.html"), 401, "UNAUTHORIZED");
	}

	@Test
	void apiWorksNextToTheDashboard() {
		String password = OWNER_PASSWORD.replace("\\", "\\\\").replace("\"", "\\\"");
		HttpResponse<String> login = post("/api/v1/auth/login", "{\"password\": \"" + password + "\"}");
		assertThat(login.statusCode()).isEqualTo(200);
		String cookie = login.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];

		HttpResponse<String> today = send(request("/api/v1/summary/today").header("Cookie", cookie).GET());

		assertThat(today.statusCode()).isEqualTo(200);
		assertThat(json(today).path("entryCount").intValue()).isZero();
		assertProblem(send(request("/api/v1/unknown").header("Cookie", cookie).GET()), 403, "FORBIDDEN");
	}

	@Test
	void managementPortHasNoDashboard() throws Exception {
		for (String path : List.of("/", "/index.html")) {
			HttpResponse<String> response = send(
					HttpRequest.newBuilder(URI.create("http://localhost:" + this.managementPort + path)));

			assertThat(response.statusCode()).isEqualTo(404);
			assertThat(response.body()).doesNotContain("Example");
		}
	}

	private HttpResponse<byte[]> getCompressed(String path) throws IOException, InterruptedException {
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request(path).header("Accept-Encoding", "gzip").GET().build(), BodyHandlers.ofByteArray());
		}
	}

	private static void assertPage(HttpResponse<String> response, int status, String text) {
		assertThat(response.statusCode()).isEqualTo(status);
		assertThat(contentType(response)).isEqualTo("text/html;charset=UTF-8");
		assertThat(response.body()).contains(text);
	}

	private static String contentType(HttpResponse<String> response) {
		return response.headers().firstValue("Content-Type").orElseThrow();
	}

	private static String policy(HttpResponse<String> response) {
		return response.headers().firstValue("Content-Security-Policy").orElseThrow();
	}

	private static String hash(String script) throws Exception {
		return "'sha256-" + Base64.getEncoder()
			.encodeToString(MessageDigest.getInstance("SHA-256").digest(script.getBytes(StandardCharsets.UTF_8))) + "'";
	}

}
