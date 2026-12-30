package sammich.product;

import java.math.BigDecimal;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

import sammich.RestTests;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class ProductRestTests extends RestTests {

	private static final String PRODUCTS = "/api/v1/products";

	private static final String UNKNOWN_ID = "00000000-0000-0000-0000-000000000099";

	/** The request from the architecture document. */
	private static final String SKYR = """
			{
			  "name": "Skyr Natur",
			  "brand": "Example Dairy",
			  "basis": "G",
			  "kcal": 63,
			  "protein": 11,
			  "carbs": 4,
			  "fat": 0.2,
			  "fibre": null,
			  "polyols": null,
			  "valuesPer": 100,
			  "servingSize": 150
			}""";

	/** The product from the architecture document, without the ID. */
	private static final String SKYR_FIELDS = """
			"name":"Skyr Natur","brand":"Example Dairy","basis":"G",\
			"per100":{"kcal":63,"protein":11,"carbs":4,"fat":0.2,"fibre":null,"polyols":null},"servingSize":150""";

	// Create, read, replace

	@Test
	void createsAndReadsProductWithDocumentedJson() {
		HttpResponse<String> created = post(PRODUCTS, SKYR);
		String id = json(created).path("product").path("id").asString();
		String product = "{\"id\":\"" + id + "\"," + SKYR_FIELDS + "}";

		assertThat(created.statusCode()).isEqualTo(201);
		assertThat(created.headers().firstValue("Content-Type")).hasValue("application/json");
		assertThat(created.body()).isEqualTo("{\"product\":" + product + ",\"warnings\":[]}");
		HttpResponse<String> read = get(PRODUCTS + "/" + id);
		assertThat(read.statusCode()).isEqualTo(200);
		assertThat(read.body()).isEqualTo(product);
	}

	@Test
	void writesPlainNumbersAndNulls() {
		String id = create("""
				{"name": " Erythritol ", "brand": " ", "basis": "G", "kcal": 0.00, "protein": 0, "carbs": 1e2, "fat": 0,
				 "polyols": 100.0}""");

		assertThat(get(PRODUCTS + "/" + id).body()).isEqualTo("{\"id\":\"" + id + "\"," + """
				"name":"Erythritol","brand":null,"basis":"G",\
				"per100":{"kcal":0,"protein":0,"carbs":100,"fat":0,"fibre":null,"polyols":100},"servingSize":null}""");
	}

	@Test
	void convertsPerServingLabel() {
		HttpResponse<String> response = post(PRODUCTS, """
				{"name": "Cereal", "basis": "G", "kcal": 114, "protein": 2.4, "carbs": 24, "fat": 0.6, "valuesPer": 30,
				 "servingSize": 30}""");

		assertThat(response.statusCode()).isEqualTo(201);
		assertThat(this.jdbcTemplate.queryForObject("SELECT kcal FROM product", BigDecimal.class))
			.isEqualTo(new BigDecimal("380.00"));
		assertThat(this.jdbcTemplate.queryForObject("SELECT serving_size FROM product", BigDecimal.class))
			.isEqualTo(new BigDecimal("30.00"));
	}

	@Test
	void savesImplausibleProductWithWarning() {
		HttpResponse<String> response = post(PRODUCTS, SKYR.replace("63", "264"));

		assertThat(response.statusCode()).isEqualTo(201);
		JsonNode warnings = json(response).path("warnings");
		assertThat(warnings.size()).isEqualTo(1);
		assertThat(warnings.get(0).propertyNames()).containsExactly("code", "message");
		assertThat(warnings.get(0).path("code").asString()).isEqualTo("POSSIBLE_KJ_VALUE");
		assertThat(countProducts()).isEqualTo(1);
	}

	@Test
	void replacesAllValues() {
		String id = create(SKYR);
		log(id, "2026-01-15T12:00:00Z", "250");
		Instant createdAt = timestamp("created_at");
		Instant updatedAt = timestamp("updated_at");

		HttpResponse<String> response = put(PRODUCTS + "/" + id, """
				{"name": "Skyr Drink", "basis": "ML", "kcal": 60, "protein": 10, "carbs": 4.5, "fat": 0.1}""");

		String product = "{\"id\":\"" + id + "\"," + """
				"name":"Skyr Drink","brand":null,"basis":"ML",\
				"per100":{"kcal":60,"protein":10,"carbs":4.5,"fat":0.1,"fibre":null,"polyols":null},"servingSize":null}""";
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("{\"product\":" + product + ",\"warnings\":[]}");
		assertThat(get(PRODUCTS + "/" + id).body()).isEqualTo(product);
		assertThat(timestamp("created_at")).isEqualTo(createdAt);
		assertThat(timestamp("updated_at")).isAfter(updatedAt);
		assertThat(this.jdbcTemplate.queryForMap("SELECT name, kcal_per_100, kcal FROM meal_entry"))
			.containsEntry("name", "Logged Product")
			.containsEntry("kcal_per_100", new BigDecimal("63.00"))
			.containsEntry("kcal", new BigDecimal("158.00"));
	}

	@Test
	void replacesProductWithSameNameInDifferentCase() {
		String id = create(SKYR);

		HttpResponse<String> response = put(PRODUCTS + "/" + id, SKYR.replace("Skyr Natur", "SKYR natur"));

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(json(response).path("product").path("name").asString()).isEqualTo("SKYR natur");
	}

	// Duplicates

	@Test
	void rejectsDuplicateWithExistingProduct() {
		String id = create(SKYR);
		log(id, "2026-01-15T12:00:00Z", "250");

		HttpResponse<String> response = post(PRODUCTS,
				SKYR.replace("Skyr Natur", " skyr NATUR ").replace("Example", "EXAMPLE"));

		assertProblem(response, 409, "DUPLICATE_PRODUCT");
		assertThat(response.body()).contains("\"candidates\":[{\"id\":\"" + id + "\"," + SKYR_FIELDS
				+ ",\"lastLoggedAt\":\"2026-01-15T12:00:00Z\",\"lastAmount\":250}]");
		assertThat(countProducts()).isEqualTo(1);
	}

	@Test
	void rejectsReplacingWithNameOfAnotherProduct() {
		String existing = create(product("Quark", null));
		String id = create(SKYR);

		JsonNode problem = assertProblem(put(PRODUCTS + "/" + id, product("quark", "")), 409, "DUPLICATE_PRODUCT");

		assertThat(problem.path("candidates").size()).isEqualTo(1);
		assertThat(problem.path("candidates").get(0).path("id").asString()).isEqualTo(existing);
		assertThat(get(PRODUCTS + "/" + id).body()).contains(SKYR_FIELDS);
	}

	@Test
	void storesOneOfTwoSimultaneousProducts() throws Exception {
		// Repeated, because a single pair may not overlap.
		for (int i = 0; i < 20; i++) {
			String name = "Simultaneous " + i;
			CyclicBarrier start = new CyclicBarrier(2);
			List<HttpResponse<String>> responses;
			try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
				List<CompletableFuture<HttpResponse<String>>> requests = List.of(
						CompletableFuture.supplyAsync(() -> postAfter(start, name), executor),
						CompletableFuture.supplyAsync(() -> postAfter(start, name), executor));
				responses = requests.stream().map(CompletableFuture::join).toList();
			}

			assertThat(responses).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(201, 409);
			HttpResponse<String> created = responses.stream().filter((r) -> r.statusCode() == 201).findFirst().get();
			HttpResponse<String> rejected = responses.stream().filter((r) -> r.statusCode() == 409).findFirst().get();
			JsonNode problem = assertProblem(rejected, 409, "DUPLICATE_PRODUCT");
			assertThat(problem.path("candidates").get(0).path("id"))
				.isEqualTo(json(created).path("product").path("id"));
			assertThat(this.jdbcTemplate.queryForObject("SELECT count(*) FROM product WHERE name = ?", Integer.class,
					name))
				.isEqualTo(1);
		}
	}

	// Search

	@ParameterizedTest
	@CsvSource({ "Skir Natur, Skyr Natur", "Quark, Magerquark", "Ei, Hühnerei", "hafer flocken, Haferflocken zart",
			"Joghurt, Jogurt Natur", "HÜHNER, Hühnerei", "example mill, Haferflocken zart" })
	void findsProduct(String query, String expected) {
		createSearchProducts();

		assertThat(names(search(query, 20))).contains(expected);
	}

	@Test
	void findsNothingForUnrelatedQuery() {
		createSearchProducts();

		HttpResponse<String> response = get(PRODUCTS + "?query=tomato");

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("{\"candidates\":[]}");
	}

	/** The query has 20 trigrams. The first name shares 9 of them, which is exactly 0.45, the second 8. */
	@Test
	void findsProductWithExactlyTheMinimumSimilarity() {
		create(product("abcdefghi", null));
		create(product("abcdefgh", null));

		assertThat(names(search("abcdefghijklmnopqrs", 20))).containsExactly("abcdefghi");
	}

	@Test
	void returnsDocumentedCandidate() {
		String id = create(SKYR);
		String expected = "{\"candidates\":[{\"id\":\"" + id + "\"," + SKYR_FIELDS;

		assertThat(get(PRODUCTS + "?query=skyr").body())
			.isEqualTo(expected + ",\"lastLoggedAt\":null,\"lastAmount\":null}]}");
		log(id, "2026-01-15T12:00:00Z", "250");
		log(id, "2026-01-16T07:15:00Z", "120.5");
		log(id, "2026-01-14T12:00:00Z", "80");
		assertThat(get(PRODUCTS + "?query=skyr").body())
			.isEqualTo(expected + ",\"lastLoggedAt\":\"2026-01-16T07:15:00Z\",\"lastAmount\":120.5}]}");
	}

	@Test
	void ordersByExactNameThenSimilarityThenLastLoggedThenName() {
		create(product("Milk Chocolate", null));
		log(create(product("Milk Bread", null)), "2026-01-15T12:00:00Z", "10");
		log(create(product("Milk Rice", null)), "2026-01-16T12:00:00Z", "10");
		create(product("Milk Cake", null));
		log(create(product("Buttermilk", null)), "2026-01-17T12:00:00Z", "10");
		create(product("milk", "Example Dairy"));

		// Buttermilk contains the query, but is less similar than names with the whole word.
		assertThat(names(search("Milk", 20))).containsExactly("milk", "Milk Rice", "Milk Bread", "Milk Cake",
				"Milk Chocolate", "Buttermilk");
	}

	@Test
	void ordersWithoutQueryByLastLoggedThenName() {
		create(product("banana", null));
		create(product("Cherry", null));
		create(product("Apple", null));
		log(create(product("Old", null)), "2026-01-15T12:00:00Z", "10");
		log(create(product("New", null)), "2026-01-16T12:00:00Z", "10");

		assertThat(names(get(PRODUCTS + "?limit=20"))).containsExactly("New", "Old", "Apple", "banana", "Cherry");
	}

	@Test
	void limitsNumberOfResults() {
		for (int i = 10; i < 32; i++) {
			create(product("Item " + i, null));
		}

		assertThat(names(get(PRODUCTS))).containsExactly("Item 10", "Item 11", "Item 12", "Item 13", "Item 14");
		assertThat(names(get(PRODUCTS + "?limit=1"))).containsExactly("Item 10");
		assertThat(names(get(PRODUCTS + "?limit=20"))).hasSize(20);
		assertThat(names(get(PRODUCTS + "?query=item"))).hasSize(5);
		assertThat(names(search("item", 1))).hasSize(1);
		assertThat(names(search("item", 20))).hasSize(20);
	}

	@Test
	void treatsWildcardsAsOrdinaryCharacters() {
		create(product("Chocolate 70%", null));
		create(product("Snake_Case", null));
		create(product("Back\\slash", null));
		create(product("Plain", null));

		assertThat(names(search("%", 20))).containsExactly("Chocolate 70%");
		assertThat(names(search("_", 20))).containsExactly("Snake_Case");
		assertThat(names(search("\\", 20))).containsExactly("Back\\slash");
	}

	@Test
	void searchDoesNotChangeThresholdOfPooledConnections() {
		createSearchProducts();
		String threshold = "SELECT current_setting('pg_trgm.word_similarity_threshold')";

		// Sequential requests and queries reuse the connections of the pool.
		for (int i = 0; i < 30; i++) {
			assertThat(names(search("Skir Natur", 20))).contains("Skyr Natur");
			assertThat(this.jdbcTemplate.queryForObject("SELECT 'skir natur' <% 'skyr natur example dairy'",
					Boolean.class))
				.isFalse();
			assertThat(this.jdbcTemplate.queryForObject(threshold, String.class)).isEqualTo("0.6");
		}
	}

	// Errors

	@Test
	void reportsAllFieldErrorsTogether() {
		JsonNode problem = assertProblem(post(PRODUCTS, """
				{"name": " ", "brand": 5, "basis": "KG", "kcal": "63", "protein": -1, "carbs": true, "fiber": 3,
				 "servingSize": 0.001, "productId": null}"""), 400, "VALIDATION_FAILED");

		assertThat(problem.path("errors").values())
			.extracting((error) -> error.path("field").asString(), (error) -> error.path("message").asString())
			.containsExactlyInAnyOrder(tuple("name", "is required"), tuple("brand", "must be a text"),
					tuple("basis", "must be G or ML"), tuple("kcal", "must be a number"),
					tuple("protein", "must not be negative"), tuple("carbs", "must be a number"),
					tuple("fat", "is required"), tuple("fiber", "is not a known field"),
					tuple("servingSize", "must be at least 0.01 and at most 999999.99"),
					tuple("productId", "is not a known field"));
		assertThat(countProducts()).isZero();
	}

	@Test
	void reportsRuleAboutSeveralFieldsWithoutField() {
		JsonNode problem = assertProblem(post(PRODUCTS, SKYR.replace("\"protein\": 11", "\"protein\": 101")), 400,
				"VALIDATION_FAILED");

		assertThat(problem.path("errors").size()).isEqualTo(1);
		assertThat(problem.path("errors").get(0).path("field").isNull()).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "null", "[]", "5", "{", "{\"name\": \"Skyr\"", "{\"kcal\": 1e99999999999}",
			"{\"kcal\": NaN}", "{\"kcal\": 1, \"kcal\": 2}", "{} {}" })
	void rejectsMalformedJson(String body) {
		JsonNode problem = assertProblem(post(PRODUCTS, body), 400, "VALIDATION_FAILED");

		assertThat(problem.path("errors").size()).isEqualTo(1);
		assertThat(problem.path("errors").get(0).path("field").isNull()).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = { "1e1000000000", "1e-1000000000", "-1e1000000000" })
	void rejectsNumbersWithTooManyDigits(String number) {
		JsonNode problem = assertProblem(post(PRODUCTS, SKYR.replace("63", number)), 400, "VALIDATION_FAILED");

		assertThat(problem.path("errors").size()).isEqualTo(1);
		assertThat(problem.path("errors").get(0).path("field").asString()).isEqualTo("kcal");
	}

	@Test
	void rejectsInvalidId() {
		for (HttpResponse<String> response : List.of(get(PRODUCTS + "/abc"), put(PRODUCTS + "/abc", SKYR))) {
			JsonNode problem = assertProblem(response, 400, "VALIDATION_FAILED");
			assertThat(problem.path("errors").get(0).path("field").asString()).isEqualTo("id");
			assertThat(problem.path("errors").get(0).path("message").asString()).isEqualTo("must be a UUID");
		}
	}

	@ParameterizedTest
	@CsvSource({ "limit=0, limit", "limit=21, limit", "limit=abc, limit", "limit=99999999999, limit", "query=, query",
			"query=%20%20, query", "query=a%00b, query" })
	void rejectsInvalidSearch(String parameters, String field) {
		JsonNode problem = assertProblem(get(PRODUCTS + "?" + parameters), 400, "VALIDATION_FAILED");

		assertThat(problem.path("errors").get(0).path("field").asString()).isEqualTo(field);
	}

	@Test
	void limitsLengthOfQuery() {
		assertThat(search("q".repeat(200), 1).statusCode()).isEqualTo(200);
		assertProblem(search("q".repeat(201), 1), 400, "VALIDATION_FAILED");
	}

	@Test
	void reportsUnknownProductAndPath() {
		assertProblem(get(PRODUCTS + "/" + UNKNOWN_ID), 404, "NOT_FOUND");
		assertProblem(put(PRODUCTS + "/" + UNKNOWN_ID, SKYR), 404, "NOT_FOUND");
		assertProblem(get("/api/v1/unknown"), 404, "NOT_FOUND");
		assertProblem(get("/"), 404, "NOT_FOUND");
		assertProblem(get("/error"), 404, "NOT_FOUND");
		assertThat(countProducts()).isZero();
	}

	@Test
	void rejectsUnsupportedMethodAndMediaTypes() {
		HttpResponse<String> method = send(request(PRODUCTS).DELETE());
		assertProblem(method, 405, "REQUEST_NOT_SUPPORTED");
		assertThat(method.headers().firstValue("Allow")).isPresent();
		assertProblem(send(request(PRODUCTS).header("Content-Type", "text/plain").POST(BodyPublishers.ofString(SKYR))),
				415, "REQUEST_NOT_SUPPORTED");
		assertProblem(send(request(PRODUCTS).POST(BodyPublishers.ofString(SKYR))), 415, "REQUEST_NOT_SUPPORTED");
		assertProblem(send(request(PRODUCTS).header("Content-Type", "application/json")
			.header("Accept", "text/html")
			.POST(BodyPublishers.ofString(SKYR))), 406, "REQUEST_NOT_SUPPORTED");
		assertThat(countProducts()).isZero();
	}

	private HttpResponse<String> postAfter(CyclicBarrier start, String name) {
		try {
			start.await();
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
		return post(PRODUCTS, product(name, null));
	}

	private void createSearchProducts() {
		create(SKYR);
		create(product("Magerquark", "Example Dairy"));
		create(product("Hühnerei", null));
		create(product("Haferflocken zart", "Example Mill"));
		create(product("Jogurt Natur", null));
	}

	private static String product(String name, String brand) {
		return """
				{"name": "%s", "brand": %s, "basis": "G", "kcal": 63, "protein": 11, "carbs": 4, "fat": 0.2}"""
			.formatted(name.replace("\\", "\\\\"), (brand != null) ? "\"" + brand + "\"" : "null");
	}

	private String create(String body) {
		HttpResponse<String> response = post(PRODUCTS, body);
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		return json(response).path("product").path("id").asString();
	}

	private HttpResponse<String> search(String query, int limit) {
		return get(PRODUCTS + "?query=" + encode(query) + "&limit=" + limit);
	}

	private List<String> names(HttpResponse<String> response) {
		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
		return json(response).path("candidates").values().stream().map((c) -> c.path("name").asString()).toList();
	}

	private int countProducts() {
		return this.jdbcTemplate.queryForObject("SELECT count(*) FROM product", Integer.class);
	}

	private Instant timestamp(String column) {
		return this.jdbcTemplate.queryForObject("SELECT " + column + " FROM product", Timestamp.class)
			.toInstant();
	}

	private void log(String productId, String eatenAt, String amount) {
		UUID logId = UUID.randomUUID();
		this.jdbcTemplate.update("INSERT INTO meal_log (id, request_hash, created_at) VALUES (?, ?, now())", logId,
				"a".repeat(64));
		this.jdbcTemplate.update("""
				INSERT INTO meal_entry (id, meal_log_id, product_id, name, estimated, basis, amount, kcal_per_100,
				    protein_per_100, carbs_per_100, fat_per_100, kcal, protein, carbs, fat, eaten_at, local_date,
				    created_at, updated_at)
				VALUES (?, ?, ?, 'Logged Product', false, 'G', ?, 63, 11, 4, 0.2, 158, 27.5, 10, 0.5,
				    ?::timestamptz, '2026-01-15', now(), now())""", UUID.randomUUID(), logId,
				UUID.fromString(productId), new BigDecimal(amount), eatenAt);
	}

}
