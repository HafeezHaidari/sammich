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
import java.util.function.Supplier;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import sammich.RestTests;

import static org.assertj.core.api.Assertions.assertThat;

/** Simultaneous changes of the same entry. */
class EntryConcurrencyTests extends RestTests {

	private static final String AMOUNT = "{\"amount\": 100}";

	private static final String TIME = "{\"eatenAt\": \"2026-01-05T12:00:00Z\"}";

	private static final String BOTH_CHANGES = "100.00 63.00 11.00 4.00 0.20 2026-01-05 12:00";

	@Autowired
	private DataSource dataSource;

	private String product;

	@BeforeEach
	void createProduct() {
		this.product = createProduct("Skyr Natur", "G", "63", "11", "4", "0.2", "150").toString();
	}

	@Test
	void keepsBothOfTwoSimultaneousEdits() {
		// Repeated, because a single pair may not overlap.
		for (int i = 0; i < 20; i++) {
			String path = logEntry(i);

			List<HttpResponse<String>> responses = together(() -> patch(path, AMOUNT), () -> patch(path, TIME));

			assertThat(responses).extracting(HttpResponse::statusCode).containsExactly(200, 200);
			assertThat(stored(path)).isEqualTo(BOTH_CHANGES);
		}
	}

	/** Holds the row until both edits wait for it, so they certainly overlap. */
	@Test
	void keepsBothOfTwoEditsThatWaitForTheSameEntry() throws Exception {
		String path = logEntry(0);
		try (ExecutorService executor = Executors.newFixedThreadPool(2);
				Connection connection = this.dataSource.getConnection();
				Statement statement = connection.createStatement()) {
			CompletableFuture<HttpResponse<String>> amount;
			CompletableFuture<HttpResponse<String>> time;
			connection.setAutoCommit(false);
			try {
				statement.execute("SELECT 1 FROM meal_entry FOR UPDATE");
				amount = CompletableFuture.supplyAsync(() -> patch(path, AMOUNT), executor);
				time = CompletableFuture.supplyAsync(() -> patch(path, TIME), executor);
				awaitWaiting(2);
			}
			finally {
				connection.rollback();
				connection.setAutoCommit(true);
			}

			assertThat(amount.join().statusCode()).isEqualTo(200);
			assertThat(time.join().statusCode()).isEqualTo(200);
			assertThat(stored(path)).isEqualTo(BOTH_CHANGES);
		}
	}

	@Test
	void deleteWinsAgainstSimultaneousEdit() {
		for (int i = 0; i < 20; i++) {
			String path = logEntry(i);

			List<HttpResponse<String>> responses = together(() -> patch(path, AMOUNT), () -> delete(path));

			assertThat(responses.get(0).statusCode()).as(responses.get(0).body()).isIn(200, 404);
			assertThat(responses.get(1).statusCode()).as(responses.get(1).body()).isEqualTo(200);
			// The response shows the entry as it was last.
			assertThat(json(responses.get(1)).path("deleted").path("amount").intValue())
				.isEqualTo((responses.get(0).statusCode() == 200) ? 100 : 250);
			assertThat(this.jdbcTemplate.queryForObject("SELECT count(*) FROM meal_entry", Integer.class)).isZero();
		}
	}

	private String logEntry(int number) {
		HttpResponse<String> response = post("/api/v1/meals", """
				{"idempotencyKey": "simultaneous-%d", "eatenAt": "2026-01-04T08:00:00Z", "items": [\
				{"productId": "%s", "amount": 250}]}""".formatted(number, this.product));
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		return "/api/v1/entries/" + json(response).path("entries").get(0).path("id").asString();
	}

	private String stored(String path) {
		return this.jdbcTemplate.queryForObject("""
				SELECT concat_ws(' ', amount, kcal, protein, carbs, fat, local_date,
				    to_char(eaten_at AT TIME ZONE 'UTC', 'HH24:MI'))
				FROM meal_entry WHERE id = ?::uuid""", String.class, path.substring(path.lastIndexOf('/') + 1));
	}

	private void awaitWaiting(int calls) throws InterruptedException {
		long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
		while (this.jdbcTemplate.queryForObject("SELECT count(DISTINCT pid) FROM pg_locks WHERE NOT granted",
				Integer.class) < calls) {
			assertThat(System.nanoTime()).as(calls + " calls wait for a lock").isLessThan(deadline);
			Thread.sleep(20);
		}
	}

	private static List<HttpResponse<String>> together(Supplier<HttpResponse<String>> first,
			Supplier<HttpResponse<String>> second) {
		CyclicBarrier start = new CyclicBarrier(2);
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			List<CompletableFuture<HttpResponse<String>>> requests = List.of(first, second)
				.stream()
				.map((request) -> CompletableFuture.supplyAsync(() -> after(start, request), executor))
				.toList();
			return requests.stream().map(CompletableFuture::join).toList();
		}
	}

	private static HttpResponse<String> after(CyclicBarrier start, Supplier<HttpResponse<String>> request) {
		try {
			start.await();
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
		return request.get();
	}

}
