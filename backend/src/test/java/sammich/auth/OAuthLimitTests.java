package sammich.auth;

import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** What strangers can do without a login has limits, and never harms an app that is connected. */
class OAuthLimitTests extends OAuthTests {

	private static final String METADATA = "{\"redirect_uris\": [\"" + REDIRECT
			+ "\"], \"token_endpoint_auth_method\": \"none\"}";

	private final AtomicInteger addresses = new AtomicInteger();

	@Autowired
	private DataSource dataSource;

	private HttpResponse<String> registerFrom(String address) {
		return send(withJson(request(REGISTER).header("X-Forwarded-For", address), "POST", METADATA));
	}

	@Test
	void tenRegistrationsPerAddressInAnHour() {
		for (int i = 0; i < 10; i++) {
			assertThat(registerFrom("198.51.100.99, 192.0.2.1").statusCode()).isEqualTo(201);
		}

		this.clock.set("2026-12-29T19:41:30Z");
		HttpResponse<String> limited = registerFrom("192.0.2.1");
		assertOAuthError(limited, 429, "temporarily_unavailable");
		assertThat(limited.headers().allValues("Retry-After")).containsExactly("30");
		assertThat(registerFrom("192.0.2.2").statusCode()).isEqualTo(201);
		assertThat(registerFrom("192.0.2.1, 192.0.2.3").statusCode()).isEqualTo(201);

		this.clock.set("2026-12-29T19:42:00Z");
		assertThat(registerFrom("192.0.2.1").statusCode()).isEqualTo(201);
	}

	@Test
	void addressesOfOneIpv6NetworkShareLimit() {
		for (int i = 0; i < 10; i++) {
			assertThat(registerFrom("2001:db8:1:2::" + i).statusCode()).isEqualTo(201);
		}

		assertOAuthError(registerFrom("2001:db8:1:2:ffff::1"), 429, "temporarily_unavailable");
		assertThat(registerFrom("2001:db8:1:3::1").statusCode()).isEqualTo(201);
	}

	/** Registrations do not block logging in, and refused ones are not counted. */
	@Test
	void registrationsAndFailedAttemptsAreCountedApart() {
		for (int i = 0; i < 11; i++) {
			registerFrom("192.0.2.1");
		}
		assertUnauthorized(send(withJson(request(LOGIN).header("X-Forwarded-For", "192.0.2.1"), "POST",
				"{\"password\": \"wrong password\"}")));
		for (int i = 0; i < 11; i++) {
			assertOAuthError(post(REGISTER, "{}"), 400, "invalid_redirect_uri");
		}
		assertThat(post(REGISTER, METADATA).statusCode()).isEqualTo(201);
	}

	/** Registers 100 apps that never ask for anything, oldest first, and returns their IDs. */
	private List<String> registerWaitingApps() {
		List<String> ids = new ArrayList<>();
		for (int i = 0; i < 100; i++) {
			this.clock.set("2026-12-29T18:42:00.%03dZ".formatted(i));
			ids.add(registerNew());
		}
		return ids;
	}

	/** Registers an app from an address that was not used before. */
	private String registerNew() {
		int number = this.addresses.incrementAndGet();
		HttpResponse<String> response = registerFrom("10.2." + number / 250 + "." + number % 250);
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		return json(response).path("client_id").asString();
	}

	private Set<String> waitingApps() {
		return new HashSet<>(this.jdbcTemplate
			.queryForList("SELECT id::text FROM oauth_app WHERE connected_at IS NULL", String.class));
	}

	/** Registers an app, and checks that it took the place of this one and of no other. */
	private void assertReplacedByNext(String removed) {
		Set<String> expected = waitingApps();
		assertThat(expected).hasSize(100).contains(removed);
		expected.remove(removed);
		expected.add(registerNew());
		assertThat(waitingApps()).isEqualTo(expected);
	}

	@Test
	void floodOfRegistrationsNeitherFillsTableNorBlocksApps() throws Exception {
		String clientId = register(REDIRECT);
		String token = accessToken(token(exchange(clientId, REDIRECT, code(clientId, REDIRECT))));
		String revokedId = register(REDIRECT);
		String revoked = accessToken(token(exchange(revokedId, REDIRECT, code(revokedId, REDIRECT))));
		this.jdbcTemplate.update("UPDATE access_token SET revoked_at = created_at WHERE token_hash = ?",
				Secrets.hash(revoked));

		Set<Integer> statuses = ConcurrentHashMap.newKeySet();
		try (ExecutorService executor = Executors.newFixedThreadPool(16)) {
			for (int i = 0; i < 10_000; i++) {
				String address = "10.0." + i / 250 + "." + i % 250;
				executor.execute(() -> statuses.add(registerFrom(address).statusCode()));
			}
		}

		assertThat(statuses).isEqualTo(Set.of(201));
		assertThat(waitingApps()).hasSize(100);
		assertThat(count("oauth_app")).isEqualTo(102);
		assertThat(mcp(token).statusCode()).isEqualTo(200);
		assertProblem(mcp(revoked), 401, "UNAUTHORIZED");
		for (String id : List.of(clientId, revokedId)) {
			assertThat(mcp(accessToken(token(exchange(id, REDIRECT, code(id, REDIRECT))))).statusCode()).isEqualTo(200);
		}

		// The next registration cleans up.
		this.clock.set("2026-12-30T18:42:00Z");
		assertThat(registerFrom("192.0.2.1").statusCode()).isEqualTo(201);
		assertThat(count("oauth_app")).isEqualTo(3);
		requestId(authorization(clientId, REDIRECT));
	}

	@Test
	void strangersCannotBlockNewApp() {
		List<String> strangers = registerWaitingApps();

		String clientId = registerNew();

		Set<String> expected = new HashSet<>(strangers.subList(1, 100));
		expected.add(clientId);
		assertThat(waitingApps()).isEqualTo(expected);
		String token = accessToken(token(exchange(clientId, REDIRECT, code(clientId, REDIRECT))));
		assertThat(mcp(token).statusCode()).isEqualTo(200);
	}

	@Test
	void appsInUseDoNotMakeRoom() {
		List<String> ids = registerWaitingApps();
		String open = requestId(authorization(ids.get(0), REDIRECT));
		String code = code(ids.get(1), REDIRECT);
		code(ids.get(2), REDIRECT);
		String refused = requestId(authorization(ids.get(3), REDIRECT));
		requestId(authorization(ids.get(4), REDIRECT));

		assertReplacedByNext(ids.get(5));
		assertThat(decide(refused, false).statusCode()).isEqualTo(200);
		assertReplacedByNext(ids.get(3));

		// What was kept still works. Both apps are connected now, so there is room for two others.
		accessToken(token(exchange(ids.get(0), REDIRECT, answer(allow(open), REDIRECT).get("code"))));
		accessToken(token(exchange(ids.get(1), REDIRECT, code)));
		registerNew();
		registerNew();

		this.clock.set("2026-12-29T18:43:00.099Z");
		assertReplacedByNext(ids.get(2));
		assertReplacedByNext(ids.get(6));
		this.clock.set("2026-12-29T18:52:00.099Z");
		assertReplacedByNext(ids.get(4));
	}

	/** The refusal does not even wait for others that register. */
	@Test
	void newAppsWaitWhileAllOthersAreInUse() throws Exception {
		List<String> ids = registerWaitingApps();
		for (String id : ids.subList(1, 100)) {
			requestId(authorization(id, REDIRECT));
		}
		code(ids.getFirst(), REDIRECT);

		HttpResponse<String> full;
		try (Connection connection = this.dataSource.getConnection(); Statement statement = connection.createStatement();
				ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			connection.setAutoCommit(false);
			statement.execute("LOCK TABLE oauth_app IN SHARE ROW EXCLUSIVE MODE");
			Future<HttpResponse<String>> response = executor.submit(() -> registerFrom("192.0.2.1"));
			try {
				full = response.get(10, TimeUnit.SECONDS);
			}
			finally {
				connection.rollback();
			}
		}
		assertOAuthError(full, 503, "temporarily_unavailable");
		assertThat(full.headers().allValues("Retry-After")).containsExactly("600");
		assertThat(json(full).path("error_description").asString()).endsWith("Try again in 10 minutes.");
		assertThat(waitingApps()).isEqualTo(Set.copyOf(ids));

		this.clock.set("2026-12-29T18:52:00.099Z");
		String clientId = registerNew();
		accessToken(token(exchange(clientId, REDIRECT, code(clientId, REDIRECT))));
	}

	/**
	 * Registrations need the places of apps that are just asking. An app is either kept, and then everything
	 * works up to its token, or it is unknown.
	 */
	@Test
	void appsAskWhileOthersNeedTheirPlace() throws Exception {
		String session = credential(TokenKind.SESSION);
		int asked = 0;
		int unknown = 0;
		for (int round = 0; round < 40; round++) {
			this.jdbcTemplate.execute("TRUNCATE oauth_code, oauth_request, oauth_app");
			this.jdbcTemplate.update("""
					INSERT INTO oauth_app (id, redirect_uris, created_at)
					SELECT gen_random_uuid(), ARRAY[?], '2026-12-29T18:00:00Z'::timestamptz + number * interval '1 second'
					FROM generate_series(1, 100) number""", REDIRECT);
			List<String> oldest = this.jdbcTemplate
				.queryForList("SELECT id::text FROM oauth_app ORDER BY created_at LIMIT 12", String.class);
			CountDownLatch start = new CountDownLatch(1);
			List<Future<Boolean>> apps = new ArrayList<>();
			List<Future<String>> registrations = new ArrayList<>();
			try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
				for (String id : oldest) {
					registrations.add(executor.submit(() -> {
						start.await();
						return registerNew();
					}));
					apps.add(executor.submit(() -> {
						start.await();
						return connectsUnlessUnknown(id, session);
					}));
				}
				start.countDown();
				for (Future<String> registration : registrations) {
					registration.get(60, TimeUnit.SECONDS);
				}
				for (Future<Boolean> app : apps) {
					if (app.get(60, TimeUnit.SECONDS)) {
						asked++;
					}
					else {
						unknown++;
					}
				}
			}
			assertThat(waitingApps()).hasSizeLessThanOrEqualTo(100);
		}

		// Otherwise, the two would never have met.
		assertThat(asked).isPositive();
		assertThat(unknown).isPositive();
	}

	private boolean connectsUnlessUnknown(String clientId, String session) {
		HttpResponse<String> response = authorize(authorization(clientId, REDIRECT));
		if (response.statusCode() == 400) {
			assertUnknownApp(response);
			return false;
		}
		HttpResponse<String> decision = send(
				withJson(session(CONNECTIONS + requestIdOf(response), session), "POST", "{\"allow\": true}"));
		assertThat(decision.statusCode()).as(decision.body()).isEqualTo(200);
		String code = answer(json(decision).path("redirectTo").asString(), REDIRECT).get("code");
		accessToken(token(exchange(clientId, REDIRECT, code)));
		return true;
	}

	private void assertUnknownApp(HttpResponse<String> response) {
		assertRefused(response);
		assertThat(response.body()).isEqualTo(authorize(authorization(UNKNOWN_ID, REDIRECT)).body());
	}

	/** The app is found, because its removal is not finished. Then, storing the request waits for the removal. */
	@Test
	void appRemovedWhileItAsksIsUnknown() throws Exception {
		String clientId = register(REDIRECT);

		HttpResponse<String> response = whileAppIsRemoved(clientId,
				() -> authorize(authorization(clientId, REDIRECT)));

		assertUnknownApp(response);
		assertThat(count("oauth_request")).isZero();
	}

	/** Both use rows that are removed with the app, and must not wait for it while they lock them. */
	@Test
	void appRemovedWhileItConnectsIsUnknown() throws Exception {
		String asking = register(REDIRECT);
		String request = requestId(authorization(asking, REDIRECT));
		assertProblem(whileAppIsRemoved(asking, () -> decide(request, true)), 404, "NOT_FOUND");

		String exchanging = register(REDIRECT);
		Map<String, String> exchange = exchange(exchanging, REDIRECT, code(exchanging, REDIRECT));
		assertOAuthError(whileAppIsRemoved(exchanging, () -> token(exchange)), 400, "invalid_grant");
		assertThat(appTokens()).isZero();
	}

	/** Locks the app, waits until the request waits for it, and then removes the app. */
	private HttpResponse<String> whileAppIsRemoved(String clientId, Callable<HttpResponse<String>> request)
			throws Exception {
		try (Connection connection = this.dataSource.getConnection(); Statement statement = connection.createStatement();
				ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			connection.setAutoCommit(false);
			statement.execute("SELECT FROM oauth_app WHERE id = '" + clientId + "' FOR UPDATE");
			Future<HttpResponse<String>> response = executor.submit(request);
			try {
				String waiting = "pg_stat_activity WHERE datname = current_database() AND wait_event_type = 'Lock'";
				for (int i = 0; count(waiting) == 0; i++) {
					assertThat(i).as("Attempts until the request waits").isLessThan(1000);
					Thread.sleep(10);
				}
				statement.execute("DELETE FROM oauth_app WHERE id = '" + clientId + "'");
				connection.commit();
			}
			finally {
				connection.rollback();
			}
			return response.get(10, TimeUnit.SECONDS);
		}
	}

	@Test
	void appWhoseRequestIsJustBeingStoredIsKept() throws Exception {
		List<String> ids = registerWaitingApps();
		String request = UNKNOWN_ID;
		try (Connection connection = this.dataSource.getConnection();
				Statement statement = connection.createStatement()) {
			connection.setAutoCommit(false);
			statement.execute("""
					INSERT INTO oauth_request (id, app_id, redirect_uri, code_challenge, resource, created_at, expires_at)
					VALUES ('%s', '%s', '%s', '', '', '2026-12-29T18:42:00Z', '2026-12-29T18:52:00Z')"""
				.formatted(request, ids.getFirst(), REDIRECT));
			try {
				assertReplacedByNext(ids.get(1));
				connection.commit();
			}
			finally {
				connection.rollback();
			}
		}

		allow(request);
	}

	@Test
	void appWithoutTokenEndsAfterOneDay() {
		String clientId = register(REDIRECT);
		String token = accessToken(token(exchange(clientId, REDIRECT, code(clientId, REDIRECT))));
		String unused = register(REDIRECT);

		this.clock.set("2026-12-30T18:41:59Z");
		requestId(authorization(unused, REDIRECT));
		this.clock.set("2026-12-30T18:42:00Z");
		assertRefused(authorize(authorization(unused, REDIRECT)));
		requestId(authorization(clientId, REDIRECT));
		assertThat(mcp(token).statusCode()).isEqualTo(200);
		assertThat(count("oauth_app")).isEqualTo(1);
	}

	/** The owner agrees shortly before the day ends, and the app is removed only if it does not use the code. */
	@Test
	void appIsNotRemovedWhileItConnects() {
		String clientId = register(REDIRECT);
		this.clock.set("2026-12-30T18:41:50Z");
		String code = code(clientId, REDIRECT);

		this.clock.set("2026-12-30T18:42:10Z");
		register(REDIRECT);

		accessToken(token(exchange(clientId, REDIRECT, code)));
	}

	@Test
	void appHasOnlyItsNewestRequests() {
		String clientId = register(REDIRECT);
		String other = requestId(authorization(register(REDIRECT), REDIRECT));
		String first = requestId(authorization(clientId, REDIRECT));
		String newest = null;
		for (int i = 1; i <= 30; i++) {
			this.clock.set("2026-12-29T18:42:%02dZ".formatted(i));
			newest = requestId(authorization(clientId, REDIRECT));
		}

		assertThat(count("oauth_request")).isEqualTo(11);
		assertProblem(decide(first, true), 404, "NOT_FOUND");
		allow(newest);
		allow(other);
	}

	@Test
	void expiredRequestsAndCodesAreRemoved() {
		String clientId = register(REDIRECT);
		code(clientId, REDIRECT);
		accessToken(token(exchange(clientId, REDIRECT, code(clientId, REDIRECT))));
		requestId(authorization(clientId, REDIRECT));
		assertThat(count("oauth_code")).isEqualTo(2);

		this.clock.set("2026-12-29T18:52:00Z");
		register(REDIRECT);
		assertThat(count("oauth_request")).isZero();
		assertThat(count("oauth_code")).isEqualTo(1);

		// Used codes stay as long as their tokens.
		this.clock.set("2027-12-29T18:42:00Z");
		register(REDIRECT);
		assertThat(count("oauth_code")).isZero();
	}

	/** Both clean up the same rows, and must not wait for each other. */
	@Test
	void registrationsAndRequestsCleanUpAtTheSameTime() throws Exception {
		String clientId = register(REDIRECT);
		accessToken(token(exchange(clientId, REDIRECT, code(clientId, REDIRECT))));
		Set<Integer> statuses = ConcurrentHashMap.newKeySet();
		for (int round = 0; round < 40; round++) {
			this.jdbcTemplate.update("""
					INSERT INTO oauth_request (id, app_id, redirect_uri, code_challenge, resource, created_at, expires_at)
					SELECT gen_random_uuid(), ?::uuid, 'https://app.example.org/', '', '', '2020-01-01', '2020-01-01'
					FROM generate_series(1, 300)""", clientId);
			try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
				for (int i = 0; i < 8; i++) {
					String address = "10.1." + round + "." + i;
					boolean registers = i % 2 == 0;
					executor.execute(() -> statuses.add(
							(registers ? registerFrom(address) : authorize(authorization(clientId, REDIRECT))).statusCode()));
				}
			}
		}

		assertThat(statuses).isSubsetOf(201, 302, 503);
	}

	@Test
	void failedExchangesCountAsFailedAttempts() {
		String clientId = register(REDIRECT);
		Map<String, String> right = exchange(clientId, REDIRECT, code(clientId, REDIRECT));
		for (int i = 0; i < 5; i++) {
			assertOAuthError(tokenFrom("192.0.2.1", with(right, "code", "wrong")), 400, "invalid_grant");
			assertOAuthError(tokenFrom("192.0.2.1", with(right, "client_id", UNKNOWN_ID)), 401, "invalid_client");
		}

		HttpResponse<String> blocked = tokenFrom("192.0.2.1", with(right, "code", "wrong"));
		assertOAuthError(blocked, 429, "temporarily_unavailable");
		assertThat(blocked.headers().allValues("Retry-After")).containsExactly("900");
		assertRateLimited(send(withJson(request(LOGIN).header("X-Forwarded-For", "192.0.2.1"), "POST",
				"{\"password\": \"wrong password\"}")), 900);
		assertOAuthError(tokenFrom("192.0.2.2", with(right, "code", "wrong")), 400, "invalid_grant");
		// Like a valid token, a valid code always works.
		accessToken(tokenFrom("192.0.2.1", right));
	}

	private HttpResponse<String> tokenFrom(String address, Map<String, String> parameters) {
		return send(withForm(request(TOKEN), form(parameters)).header("X-Forwarded-For", address));
	}

}
