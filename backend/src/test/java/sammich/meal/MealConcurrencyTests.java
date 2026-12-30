package sammich.meal;

import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import sammich.RestTests;

import static org.assertj.core.api.Assertions.assertThat;

/** Simultaneous calls with the same key. */
class MealConcurrencyTests extends RestTests {

	private static final String MEALS = "/api/v1/meals";

	@Autowired
	private DataSource dataSource;

	@Test
	void storesSimultaneousMealsWithSameContentOnce() {
		// Repeated, because a single pair may not overlap.
		for (int i = 0; i < 20; i++) {
			String key = "simultaneous-" + i;

			List<HttpResponse<String>> responses = postTogether(body(key, "Banana"), body(key, "Banana"));

			assertThat(responses).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(201, 200);
			assertThat(responses).extracting((response) -> json(response).path("mealLogId").asString())
				.containsOnly(json(responses.getFirst()).path("mealLogId").asString());
			assertThat(responses).extracting((response) -> json(response).path("entries").get(0).path("id").asString())
				.containsOnly(json(responses.getFirst()).path("entries").get(0).path("id").asString());
			assertThat(count("meal_log")).isEqualTo(i + 1);
			assertThat(count("meal_entry")).isEqualTo(i + 1);
		}
	}

	@Test
	void storesOneOfTwoSimultaneousMealsWithDifferentContent() {
		for (int i = 0; i < 20; i++) {
			String key = "simultaneous-" + i;

			List<HttpResponse<String>> responses = postTogether(body(key, "Banana"), body(key, "Apple"));

			assertThat(responses).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(201, 409);
			HttpResponse<String> rejected = responses.stream().filter((r) -> r.statusCode() == 409).findFirst().get();
			assertProblem(rejected, 409, "IDEMPOTENCY_CONFLICT");
			assertThat(count("meal_log")).isEqualTo(i + 1);
			assertThat(count("meal_entry")).isEqualTo(i + 1);
		}
	}

	/**
	 * A trigger stops the first call after it has inserted its key, until the test releases the
	 * advisory lock, and then lets it fail. By then the second call is waiting for the key.
	 */
	@Test
	void secondCallStoresMealIfFirstOneFailsAfterInsertingItsKey() throws Exception {
		this.jdbcTemplate.execute("CREATE SEQUENCE test_calls");
		this.jdbcTemplate.execute("""
				CREATE FUNCTION test_fail_first() RETURNS trigger LANGUAGE plpgsql AS $$
				BEGIN
				    IF nextval('test_calls') = 1 THEN
				        PERFORM pg_advisory_xact_lock(6);
				        RAISE EXCEPTION 'first call fails';
				    END IF;
				    RETURN NEW;
				END $$""");
		this.jdbcTemplate.execute("""
				CREATE TRIGGER test_fail_first BEFORE INSERT ON meal_entry
				FOR EACH ROW EXECUTE FUNCTION test_fail_first()""");
		String body = body("failing-first", "Banana");
		try (ExecutorService executor = Executors.newFixedThreadPool(2);
				Connection connection = this.dataSource.getConnection();
				Statement statement = connection.createStatement()) {
			CompletableFuture<HttpResponse<String>> first;
			CompletableFuture<HttpResponse<String>> second;
			statement.execute("SELECT pg_advisory_lock(6)");
			try {
				first = CompletableFuture.supplyAsync(() -> post(MEALS, body), executor);
				awaitWaiting("advisory");
				second = CompletableFuture.supplyAsync(() -> post(MEALS, body), executor);
				awaitWaiting("transactionid");
				assertThat(second).isNotDone();
			}
			finally {
				statement.execute("SELECT pg_advisory_unlock(6)");
			}

			assertProblem(first.join(), 500, "INTERNAL_ERROR");
			assertThat(second.join().statusCode()).as(second.join().body()).isEqualTo(201);
			assertThat(json(second.join()).path("replayed").booleanValue()).isFalse();
			assertThat(count("meal_log")).isEqualTo(1);
			assertThat(count("meal_entry")).isEqualTo(1);
		}
		finally {
			this.jdbcTemplate.execute("DROP TRIGGER test_fail_first ON meal_entry");
			this.jdbcTemplate.execute("DROP FUNCTION test_fail_first");
			this.jdbcTemplate.execute("DROP SEQUENCE test_calls");
		}
	}

	private void awaitWaiting(String lockType) throws InterruptedException {
		long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
		while (this.jdbcTemplate.queryForObject("SELECT count(*) FROM pg_locks WHERE locktype = ? AND NOT granted",
				Integer.class, lockType) == 0) {
			assertThat(System.nanoTime()).as("no call waits for a lock of type " + lockType).isLessThan(deadline);
			Thread.sleep(20);
		}
	}

	private List<HttpResponse<String>> postTogether(String... bodies) {
		CyclicBarrier start = new CyclicBarrier(bodies.length);
		try (ExecutorService executor = Executors.newFixedThreadPool(bodies.length)) {
			List<CompletableFuture<HttpResponse<String>>> requests = List.of(bodies)
				.stream()
				.map((body) -> CompletableFuture.supplyAsync(() -> postAfter(start, body), executor))
				.toList();
			return requests.stream().map(CompletableFuture::join).toList();
		}
	}

	private HttpResponse<String> postAfter(CyclicBarrier start, String body) {
		try {
			start.await();
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
		return post(MEALS, body);
	}

	private static String body(String key, String description) {
		return """
				{"idempotencyKey": "%s", "items": [\
				{"estimate": {"description": "%s", "kcal": 105, "protein": 1.3, "carbs": 27, "fat": 0.4}}]}"""
			.formatted(key, description);
	}

	private int count(String table) {
		return this.jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
	}

}
