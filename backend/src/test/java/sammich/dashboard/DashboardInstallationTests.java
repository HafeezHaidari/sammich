package sammich.dashboard;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import sammich.RestTests;

import static org.assertj.core.api.Assertions.assertThat;

/** The files for installing the dashboard and for opening it offline, with invented content. */
@TestPropertySource(properties = RestTests.REAL_SECURITY)
class DashboardInstallationTests extends RestTests {

	@TempDir
	private static Path folder;

	@BeforeAll
	static void writeFiles() throws IOException {
		Files.createDirectories(folder.resolve("icons"));
		for (String file : new String[] { "index.html", "404.html", "manifest.json", "sw.js", "icons/icon-192.png",
				"apple-icon.png" }) {
			Files.writeString(folder.resolve(file), "Example of " + file);
		}
	}

	@DynamicPropertySource
	static void location(DynamicPropertyRegistry registry) {
		registry.add("sammich.dashboard.location", () -> folder.toUri().toString());
	}

	@ParameterizedTest
	@CsvSource({ "/manifest.json, application/json", "/sw.js, text/javascript;charset=UTF-8",
			"/icons/icon-192.png, image/png", "/apple-icon.png?apple-icon.example.png, image/png" })
	void areServedWithoutLoginAndCheckedBeforeEveryUse(String path, String contentType) {
		HttpResponse<String> response = get(path);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).startsWith("Example of ");
		assertThat(response.headers().allValues("Content-Type")).containsExactly(contentType);
		assertThat(response.headers().allValues("Cache-Control")).containsExactly("no-cache");
		assertThat(response.headers().firstValue("ETag")).isPresent();
		assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
		assertThat(response.headers().allValues("X-Content-Type-Options")).containsExactly("nosniff");
		assertThat(response.headers().allValues("Content-Security-Policy")).containsExactly(
				"default-src 'self'; script-src 'self'; object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'");
	}

	/** Browsers compare the service worker with the stored one, so a new version must never look unchanged. */
	@Test
	void serviceWorkerIsUnchangedOnlyWithItsOwnTag() {
		String etag = get("/sw.js").headers().firstValue("ETag").orElseThrow();

		assertThat(send(request("/sw.js").header("If-None-Match", etag).GET()).statusCode()).isEqualTo(304);
		assertThat(send(request("/sw.js").header("If-None-Match", "W/\"other\"").GET()).statusCode()).isEqualTo(200);
	}

}
