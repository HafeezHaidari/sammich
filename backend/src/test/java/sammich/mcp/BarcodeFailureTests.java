package sammich.mcp;

import java.io.IOException;
import java.io.OutputStream;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.sun.net.httpserver.HttpHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** Answers of a server that is slow, broken or hostile, and the limits. */
@ExtendWith(OutputCaptureExtension.class)
class BarcodeFailureTests extends BarcodeToolTests {

	private static final Duration MAX_TIME = Duration.ofSeconds(8);

	private static final String VALID = withSets(set("100g", 100, "g", "packaging", nutrients("63", "11")));

	@ParameterizedTest
	@ValueSource(ints = { 201, 204, 400, 401, 403, 429, 500, 502, 503 })
	void otherStatus(int status) {
		answer(status, (status == 204) ? "" : VALID);
		assertUnavailable();
	}

	@Test
	void unreadableAnswers() {
		for (String body : List.of("", "<!DOCTYPE html><html><body>Busy</body></html>", "null", "[]", "\"x\"", "{}",
				VALID.substring(0, VALID.length() / 2), VALID + "x", "{\"product\": null}", "{\"product\": []}")) {
			// The limit does not matter here.
			advanceClock(60);
			answer(200, body);
			assertUnavailable();
		}
	}

	@Test
	void notFoundNeedsItsReason() {
		for (String body : List.of("", "<html></html>", "{}", "{\"result\": {\"id\": \"no_route\"}}",
				"{\"result\": {\"id\": 1}}", "{\"result\": \"product_not_found\"}", VALID)) {
			answer(404, body);
			assertUnavailable();
		}
	}

	@Test
	void connectionThatEndsTooEarly() {
		answer((exchange) -> {
		});
		assertUnavailable();
		answer((exchange) -> {
			exchange.sendResponseHeaders(200, VALID.length() + 100);
			exchange.getResponseBody().write(VALID.getBytes(StandardCharsets.UTF_8));
			exchange.getResponseBody().flush();
		});
		assertUnavailable();
	}

	@Test
	void slowAnswers() {
		answer((exchange) -> sleep(7_000));
		assertUnavailable();
		// The headers arrive at once, and then a byte from time to time.
		answer((exchange) -> {
			exchange.sendResponseHeaders(200, 0);
			for (int i = 0; i < 70; i++) {
				exchange.getResponseBody().write(' ');
				exchange.getResponseBody().flush();
				sleep(100);
			}
			exchange.getResponseBody().write(VALID.getBytes(StandardCharsets.UTF_8));
		});
		assertUnavailable();
	}

	@Test
	void tooLargeAnswers() {
		int limit = 256 * 1024;
		answer(200, VALID + " ".repeat(limit - VALID.length()));
		assertThat(lookup().path("status").asString()).isEqualTo("FOUND");
		answer(200, VALID + " ".repeat(limit - VALID.length() + 1));
		assertUnavailable();
		// Without an end and without a length.
		answer((exchange) -> {
			exchange.sendResponseHeaders(200, 0);
			OutputStream body = exchange.getResponseBody();
			byte[] spaces = " ".repeat(8192).getBytes(StandardCharsets.UTF_8);
			for (int i = 0; i < 100_000; i++) {
				body.write(spaces);
			}
		});
		assertUnavailable();
	}

	@Test
	void deepNesting() {
		answer(200, found("\"product_name\": " + "[".repeat(100_000) + "]".repeat(100_000)));
		assertUnavailable();
		answer(200, found("\"nutrition\": " + "{\"nutrition\":".repeat(10_000) + "1" + "}".repeat(10_000)));
		assertUnavailable();
	}

	@Test
	void wrongTypes() {
		List<String> values = List.of("null", "true", "1", "-1.5", "\"x\"", "\"\"", "[]", "{}", "[[1], null]",
				"[{\"per\": 1}]", "{\"input_sets\": 1}", "{\"input_sets\": {}}",
				"{\"input_sets\": [null, 1, \"x\", [], {}]}",
				"{\"input_sets\": [{\"preparation\": \"as_sold\", \"per\": \"100g\"}]}",
				"{\"input_sets\": [{\"preparation\": \"as_sold\", \"per\": \"100g\", \"nutrients\": []}]}",
				"{\"input_sets\": [{\"preparation\": \"as_sold\", \"per\": \"100g\", \"nutrients\": {\"fat\": 1}}]}",
				"{\"input_sets\": [{\"preparation\": \"as_sold\", \"per\": \"serving\", \"per_unit\": \"g\", \"per_quantity\": \"9\"}]}");
		for (String value : values) {
			advanceClock(60);
			answer(200, found("""
					"product_name": %1$s, "brands": %1$s, "nutrition": %1$s, "product_quantity_unit": %1$s, \
					"serving_quantity": %1$s, "serving_quantity_unit": %1$s""".formatted(value)));
			assertThat(lookup().path("status").asString()).as(value).isEqualTo("INCOMPLETE");
		}
		answer(200, withSets(set("100g", 100, "g", "packaging", nutrients("\"63\"", "[11]"))));
		assertThat(lookup().path("status").asString()).isEqualTo("INCOMPLETE");
	}

	@ParameterizedTest
	@ValueSource(strings = { "1e999999999", "-1e999999999", "1e-999999999", "0e999999999", "12345678901",
			"1e99999999999" })
	void hugeNumbers(String number) {
		answer(200, withSets("\"serving_quantity_unit\": \"g\", \"serving_quantity\": " + number,
				new String[] { set("100g", 100, "g", "packaging", nutrients(number, number)),
						set("serving", 100, "g", "packaging", nutrients("63", "11")).replace("100", number) }));

		JsonNode result = lookup();

		assertThat(result.path("status").asString()).isIn("INCOMPLETE", "UNAVAILABLE");
		assertThat(result.toString()).hasSizeLessThan(1000);
	}

	@ParameterizedTest
	@ValueSource(ints = { 301, 302, 303, 307, 308 })
	void redirectIsNotFollowed(int status) {
		answer((exchange) -> {
			exchange.getResponseHeaders().set("Location", address() + "/target");
			send(exchange, exchange.getRequestURI().getPath().equals("/target") ? 200 : status, VALID);
		});
		assertUnavailable();

		assertThat(requests).extracting(Request::uri).hasSize(1).noneMatch((uri) -> uri.contains("target"));
	}

	@Test
	void eleventhLookupInAMinuteSendsNothing() {
		answer(200, VALID);
		for (int i = 0; i < 10; i++) {
			assertThat(lookup().path("status").asString()).isEqualTo("FOUND");
		}
		assertUnavailable();
		advanceClock(59);
		assertUnavailable();
		assertThat(requests).hasSize(10);

		advanceClock(1);
		assertThat(lookup().path("status").asString()).isEqualTo("FOUND");
	}

	@ParameterizedTest
	@ValueSource(ints = { 429, 503 })
	void pausesAfterTheServerRefused(int status) {
		answer(status, "");
		assertUnavailable();
		answer(200, VALID);
		advanceClock(59);
		assertUnavailable();
		assertThat(requests).hasSize(1);

		advanceClock(1);
		assertThat(lookup().path("status").asString()).isEqualTo("FOUND");
	}

	/** The pool has 5 connections. */
	@Test
	void slowLookupsBlockNobodyElse() throws Exception {
		CountDownLatch arrived = new CountDownLatch(8);
		CountDownLatch end = new CountDownLatch(1);
		answer((exchange) -> {
			arrived.countDown();
			await(end);
			send(exchange, 200, VALID);
		});
		try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
			List<Future<HttpResponse<String>>> lookups = new ArrayList<>();
			try {
				for (int i = 0; i < 8; i++) {
					lookups.add(threads.submit(() -> raw(toolCall("lookup_barcode", LOOKUP))));
				}
				assertThat(arrived.await(4, TimeUnit.SECONDS)).isTrue();

				assertThat(callJson("get_day", "{}").path("date").asString()).isEqualTo("2026-12-29");
				assertThat(lookups).noneMatch(Future::isDone);
			}
			finally {
				end.countDown();
			}
			for (Future<HttpResponse<String>> lookup : lookups) {
				assertThat(lookup.get(10, TimeUnit.SECONDS).body()).contains("FOUND");
			}
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "INFO", "DEBUG" })
	void lookupsLeaveNoDataInLog(String level, CapturedOutput output) {
		String name = "Zanzibarkeks";
		String product = VALID.replace("Skyr Natur", name).replace("Example Dairy", name).replace("63", "63.7351");
		LoggingSystem logging = LoggingSystem.get(getClass().getClassLoader());
		logging.setLogLevel(LoggingSystem.ROOT_LOGGER_NAME, LogLevel.valueOf(level));
		// The server of this test, which is not part of the application.
		logging.setLogLevel("com.sun.net.httpserver", LogLevel.OFF);
		try {
			answer(200, product);
			assertThat(callText("lookup_barcode", LOOKUP)).contains(name, "63.7351");
			assertError("lookup_barcode", LOOKUP.replace("6\"", "7\""), "VALIDATION_FAILED");
			for (HttpHandler broken : List.<HttpHandler>of((exchange) -> send(exchange, 200, name + product),
					(exchange) -> send(exchange, 200, product + " ".repeat(300_000)),
					(exchange) -> send(exchange, 500, product), (exchange) -> send(exchange, 404, product),
					(exchange) -> {
					}, (exchange) -> {
						exchange.getResponseHeaders().set("Location", "/" + name);
						send(exchange, 302, product);
					}, (exchange) -> send(exchange, 429, product))) {
				answer(broken);
				assertUnavailable();
			}
			assertUnavailable();
		}
		finally {
			logging.setLogLevel(LoggingSystem.ROOT_LOGGER_NAME, LogLevel.INFO);
			logging.setLogLevel("com.sun.net.httpserver", null);
		}

		if (level.equals("DEBUG")) {
			assertThat(output).contains(" DEBUG ");
		}
		for (String value : List.of(name, BARCODE, "4000000000007", "63.7351", this.token)) {
			// The message shows only where the value was found, and not the whole log.
			assertThat(output.getAll().lines().filter((line) -> line.contains(value)).limit(3))
				.as("Lines with a value that must not be logged")
				.isEmpty();
		}
	}

	private void assertUnavailable() {
		long start = System.nanoTime();
		assertThatCode(() -> assertThat(callText("lookup_barcode", LOOKUP)).isEqualTo(UNAVAILABLE))
			.doesNotThrowAnyException();
		assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(MAX_TIME);
	}

	private static void sleep(long millis) throws IOException {
		try {
			Thread.sleep(millis);
		}
		catch (InterruptedException ex) {
			throw new IOException(ex);
		}
	}

	private static void await(CountDownLatch latch) throws IOException {
		try {
			latch.await(4, TimeUnit.SECONDS);
		}
		catch (InterruptedException ex) {
			throw new IOException(ex);
		}
	}

}
