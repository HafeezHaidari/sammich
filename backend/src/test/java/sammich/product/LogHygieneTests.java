package sammich.product;

import java.math.BigDecimal;
import java.net.Socket;
import java.net.http.HttpRequest.BodyPublishers;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import sammich.RestTests;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Sends requests that fail in every way. None of the names and values may reach the log. */
@ExtendWith(OutputCaptureExtension.class)
@Import(LogHygieneTests.FailingController.class)
class LogHygieneTests extends RestTests {

	private static final String PRODUCTS = "/api/v1/products";

	private static final String NAME = "Zanzibarkeks";

	private static final String BRAND = "Quixotmarke";

	/** As part of a number, so it is also found in converted or rounded values. */
	private static final String VALUE = "73519";

	@Test
	void failedRequestsLeaveNoNamesOrValuesInLog(CapturedOutput output) throws Exception {
		String valid = body("\"G\"", "73.519");
		assertThat(post(PRODUCTS, valid).statusCode()).isEqualTo(201);
		assertProblem(post(PRODUCTS, valid), 409, "DUPLICATE_PRODUCT");

		assertProblem(post(PRODUCTS, body("\"" + NAME + "\"", VALUE)), 400, "VALIDATION_FAILED");
		assertProblem(post(PRODUCTS, body("\"G\"", "\"" + NAME + "\"")), 400, "VALIDATION_FAILED");
		assertProblem(post(PRODUCTS, body("\"G\"", VALUE + "e1000000000")), 400, "VALIDATION_FAILED");
		assertProblem(post(PRODUCTS, body("\"G\"", VALUE + "e99999999999")), 400, "VALIDATION_FAILED");
		assertProblem(post(PRODUCTS, body("\"G\"", NAME)), 400, "VALIDATION_FAILED");
		assertProblem(post(PRODUCTS, "{\"" + NAME + "\": " + VALUE + "}"), 400, "VALIDATION_FAILED");
		assertProblem(post(PRODUCTS, "\"" + NAME), 400, "VALIDATION_FAILED");
		assertProblem(put(PRODUCTS + "/" + NAME, valid), 400, "VALIDATION_FAILED");
		assertProblem(put(PRODUCTS + "/00000000-0000-0000-0000-000000000099", valid), 404, "NOT_FOUND");
		assertProblem(get(PRODUCTS + "?limit=" + NAME), 400, "VALIDATION_FAILED");
		assertProblem(get(PRODUCTS + "?query=" + NAME + "&limit=" + VALUE), 400, "VALIDATION_FAILED");
		assertProblem(get("/" + NAME), 404, "NOT_FOUND");
		assertProblem(send(request(PRODUCTS + "?query=" + NAME).DELETE()), 405, "REQUEST_NOT_SUPPORTED");
		assertProblem(send(request(PRODUCTS).header("Content-Type", "text/plain").POST(BodyPublishers.ofString(valid))),
				415, "REQUEST_NOT_SUPPORTED");
		assertThat(raw("GET " + PRODUCTS + "?query=" + NAME + "%zz HTTP/1.1")).startsWith("HTTP/1.1 400")
			.contains("application/problem+json", "VALIDATION_FAILED");
		assertThat(raw("GET " + PRODUCTS + "?query=" + NAME + "{ HTTP/1.1")).startsWith("HTTP/1.1 400");

		for (String failure : new String[] { "check", "duplicate", "type", "unexpected" }) {
			assertProblem(get("/test/" + failure), 500, "INTERNAL_ERROR");
		}

		// Shows that the capture works and that unexpected errors can still be found.
		assertThat(output).contains("Unexpected error", "(SQL state 23514)", "(SQL state 23505)", "(SQL state 22P02)",
				"Caused by: java.lang.IllegalArgumentException", "FailingController.unexpected");
		assertThat(output.getAll()).doesNotContainIgnoringCase(NAME)
			.doesNotContainIgnoringCase(BRAND)
			.doesNotContain(VALUE, "73.519", "73.52");
	}

	/** The driver leaves out the row that PostgreSQL adds to a constraint error. */
	@Test
	void databaseErrorsHaveNoRowData() {
		assertThatThrownBy(() -> this.jdbcTemplate.update("""
				INSERT INTO product (id, name, basis, kcal, protein, carbs, fat, created_at, updated_at)
				VALUES (gen_random_uuid(), ?, 'G', -1, 1, 1, 1, now(), now())""", NAME))
			.rootCause()
			.hasMessageContaining("product_kcal_not_negative")
			.hasMessageNotContaining(NAME);
	}

	private static String body(String basis, String kcal) {
		return """
				{"name": "%s", "brand": "%s", "basis": %s, "kcal": %s, "protein": 11, "carbs": 4, "fat": 0.2}"""
			.formatted(NAME, BRAND, basis, kcal);
	}

	/** Java's HTTP client refuses to send these requests. */
	private String raw(String requestLine) throws Exception {
		try (Socket socket = new Socket("localhost", this.port)) {
			socket.getOutputStream()
				.write((requestLine + "\r\nHost: localhost\r\nConnection: close\r\n\r\n")
					.getBytes(StandardCharsets.US_ASCII));
			return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	/** Reaches the database without the checks of the service. */
	@RestController
	static class FailingController {

		private final ProductRepository repository;

		private final JdbcTemplate jdbcTemplate;

		FailingController(ProductRepository repository, JdbcTemplate jdbcTemplate) {
			this.repository = repository;
			this.jdbcTemplate = jdbcTemplate;
		}

		@GetMapping("/test/check")
		void check() {
			save("-73.519");
		}

		@GetMapping("/test/duplicate")
		void duplicate() {
			save("73.519");
		}

		@GetMapping("/test/type")
		void type() {
			this.jdbcTemplate.queryForList("SELECT CAST(? AS text)::numeric", NAME);
		}

		@GetMapping("/test/unexpected")
		void unexpected() {
			throw new IllegalStateException(NAME, new IllegalArgumentException(VALUE));
		}

		private void save(String kcal) {
			ProductEntity entity = new ProductEntity(Instant.EPOCH);
			BigDecimal value = new BigDecimal(kcal);
			entity.setValues(NAME, BRAND, Basis.G, new Nutrients(value, value, value, value, null, null), null,
					Instant.EPOCH);
			this.repository.saveAndFlush(entity);
		}

	}

}
