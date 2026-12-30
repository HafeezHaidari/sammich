package sammich;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "management.server.port=0")
class SammichApplicationTests {

	@LocalServerPort
	private int appPort;

	@LocalManagementPort
	private int managementPort;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void runsAgainstPostgres18() {
		String version = this.jdbcTemplate.queryForObject("SHOW server_version", String.class);

		assertThat(version).startsWith("18.");
	}

	@Test
	void healthIsUpOnManagementPortWithoutDetails() throws Exception {
		HttpResponse<String> response = get(this.managementPort, "/actuator/health");

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains("\"status\":\"UP\"").doesNotContain("components", "details");
	}

	@Test
	void healthIsNotAvailableOnAppPort() throws Exception {
		assertThat(this.appPort).isNotEqualTo(this.managementPort);
		assertThat(get(this.appPort, "/actuator/health").statusCode()).isEqualTo(404);
	}

	@Test
	void otherEndpointsAreNotExposed() throws Exception {
		assertThat(get(this.managementPort, "/actuator").statusCode()).isEqualTo(404);
		assertThat(get(this.managementPort, "/actuator/env").statusCode()).isEqualTo(404);
	}

	private static HttpResponse<String> get(int port, String path) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build();
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request, HttpResponse.BodyHandlers.ofString());
		}
	}

}
