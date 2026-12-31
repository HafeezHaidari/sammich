package sammich.mcp;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** Base for tests of lookup_barcode, with a local server instead of Open Food Facts. All products are invented. */
abstract class BarcodeToolTests extends McpTests {

	static final String BARCODE = "4000000000006";

	static final String LOOKUP = "{\"barcode\": \"" + BARCODE + "\"}";

	static final String UNAVAILABLE = """
			{"status":"UNAVAILABLE","product":null,"problems":[],"warnings":[],"source":null}""";

	/** Requests that the server got. */
	static final List<Request> requests = new CopyOnWriteArrayList<>();

	private static final AtomicInteger tests = new AtomicInteger();

	private static final HttpServer server = start();

	private static volatile HttpHandler handler;

	record Request(String method, String uri, Headers headers) {
	}

	private static HttpServer start() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
			server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
			server.createContext("/", (exchange) -> {
				requests.add(new Request(exchange.getRequestMethod(), exchange.getRequestURI().toString(),
						exchange.getRequestHeaders()));
				try (exchange) {
					handler.handle(exchange);
				}
			});
			server.start();
			return server;
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	@DynamicPropertySource
	static void address(DynamicPropertyRegistry registry) {
		registry.add("sammich.open-food-facts.url", BarcodeToolTests::address);
	}

	static String address() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	/** The limits belong to the application, which several tests share. So each test starts at a later time. */
	@BeforeEach
	void startAfterTheLimits() {
		requests.clear();
		answer(500, "");
		advanceClock(tests.incrementAndGet() * 120L);
	}

	void advanceClock(long seconds) {
		this.clock.set(this.clock.instant().plusSeconds(seconds).toString());
	}


	static void answer(HttpHandler newHandler) {
		handler = newHandler;
	}

	static void answer(int status, String body) {
		answer((exchange) -> send(exchange, status, body));
	}

	static void send(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, (bytes.length > 0) ? bytes.length : -1);
		exchange.getResponseBody().write(bytes);
	}

	static String found(String product) {
		return """
				{"code": "4000000000006", "errors": [], "result": {"id": "product_found"}, "status": "success", \
				"product": {%s}}""".formatted(product);
	}

	/** A product with a name and these sets. */
	static String withSets(String... sets) {
		return withSets("\"product_quantity_unit\": \"g\"", sets);
	}

	static String withSets(String fields, String[] sets) {
		return found("\"product_name\": \"Skyr Natur\", \"brands\": \"Example Dairy, Example Group\", " + fields
				+ ", \"nutrition\": {\"aggregated_set\": " + set("100g", 100, "g", "packaging", nutrients("999", "99"))
				+ ", \"input_sets\": [" + String.join(", ", sets) + "]}");
	}

	static String set(String per, int quantity, String unit, String source, String nutrients) {
		return """
				{"per": "%s", "per_quantity": %d, "per_unit": "%s", "preparation": "as_sold", "source": "%s", \
				"nutrients": {%s}}""".formatted(per, quantity, unit, source, nutrients);
	}

	/** Four values that fit together if kcal is about 62 and protein is about 11. */
	static String nutrients(String kcal, String protein) {
		return nutrient("energy-kcal", "kcal", kcal) + ", " + nutrient("proteins", "g", protein) + ", "
				+ nutrient("carbohydrates", "g", "4") + ", " + nutrient("fat", "g", "0.2");
	}

	static String nutrient(String name, String unit, String value) {
		return "\"%s\": {\"unit\": \"%s\", \"value\": %s}".formatted(name, unit, value);
	}

	JsonNode lookup() {
		return callJson("lookup_barcode", LOOKUP);
	}

	/** The product of the answer, which has to have this status. */
	JsonNode lookup(String status) {
		JsonNode result = lookup();
		assertThat(result.path("status").asString()).as(result.toString()).isEqualTo(status);
		return result.path("product");
	}

}
