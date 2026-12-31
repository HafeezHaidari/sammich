package sammich.product;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpClient.Version;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Asks Open Food Facts for a product, see "Barcode lookup" in docs/ARCHITECTURE.md. The only place that
 * sends a request to the internet. Nothing is logged, because an address contains the barcode, and
 * messages of exceptions can contain parts of the answer.
 */
@Component
class OpenFoodFactsClient {

	private static final String PATH = "/api/v3.6/product/";

	private static final String FIELDS = "product_name,brands,nutrition,product_quantity_unit,serving_quantity,serving_quantity_unit";

	private static final Duration TIMEOUT = Duration.ofSeconds(5);

	private static final int MAX_BODY_BYTES = 256 * 1024;

	/** Its limits for nesting and for the length of numbers are the defaults of Jackson. */
	private static final JsonMapper MAPPER = JsonMapper.builder()
		.enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
		.build();

	private final HttpClient http = HttpClient.newBuilder()
		.version(Version.HTTP_1_1)
		.followRedirects(Redirect.NEVER)
		.connectTimeout(TIMEOUT)
		.executor(Executors.newVirtualThreadPerTaskExecutor())
		.build();

	private final String url;

	private final String userAgent;

	private final LookupLimiter limiter;

	OpenFoodFactsClient(@Value("${sammich.open-food-facts.url}") String url,
			@Value("${spring.ai.mcp.server.version}") String version, Clock clock) {
		this.url = url;
		this.userAgent = "Sammich/" + version;
		this.limiter = new LookupLimiter(clock);
	}

	sealed interface Answer {

		/** @param product a JSON object with unchecked content */
		record Found(JsonNode product) implements Answer {
		}

		record NotFound() implements Answer {
		}

		record Unavailable() implements Answer {
		}

	}

	/** @param barcode only digits */
	Answer find(String barcode) {
		if (!this.limiter.tryRequest()) {
			return new Answer.Unavailable();
		}
		HttpResponse<byte[]> response = send(HttpRequest
			.newBuilder(URI.create(this.url + PATH + barcode + "?fields=" + FIELDS))
			.header("User-Agent", this.userAgent)
			.timeout(TIMEOUT)
			.build());
		if (response == null) {
			return new Answer.Unavailable();
		}
		return switch (response.statusCode()) {
			case 200, 404 -> read(response);
			case 429, 503 -> {
				this.limiter.refused();
				yield new Answer.Unavailable();
			}
			default -> new Answer.Unavailable();
		};
	}

	/** Returns null if there is no complete answer in time. */
	private HttpResponse<byte[]> send(HttpRequest request) {
		CompletableFuture<HttpResponse<byte[]>> response = this.http.sendAsync(request,
				BodyHandlers.limiting(BodyHandlers.ofByteArray(), MAX_BODY_BYTES));
		try {
			// The timeout of the request itself ends with the headers, so a slow body needs this one.
			return response.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
		}
		catch (ExecutionException | TimeoutException ex) {
			return null;
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			return null;
		}
		finally {
			// Closes the connection if the answer is not complete.
			response.cancel(true);
		}
	}

	private static Answer read(HttpResponse<byte[]> response) {
		JsonNode body;
		try {
			body = MAPPER.readTree(response.body());
		}
		catch (JacksonException | ArithmeticException | NumberFormatException ex) {
			return new Answer.Unavailable();
		}
		if (response.statusCode() == 404) {
			JsonNode result = body.path("result").path("id");
			// Any other 404 says nothing about the product, for example after a change of the interface.
			return (result.isString() && result.stringValue().equals("product_not_found")) ? new Answer.NotFound()
					: new Answer.Unavailable();
		}
		JsonNode product = body.path("product");
		return product.isObject() ? new Answer.Found(product) : new Answer.Unavailable();
	}

	@PreDestroy
	void close() {
		this.http.shutdownNow();
	}

}
