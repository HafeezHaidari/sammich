package sammich.auth;

import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What strangers can do without a login has limits, and never harms an app that is connected. */
class OAuthLimitTests extends OAuthTests {

	private static final String METADATA = "{\"redirect_uris\": [\"" + REDIRECT
			+ "\"], \"token_endpoint_auth_method\": \"none\"}";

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

	@Test
	void floodOfRegistrationsNeitherFillsTableNorBlocksConnectedApp() throws Exception {
		String clientId = register(REDIRECT);
		String token = accessToken(token(exchange(clientId, REDIRECT, code(clientId, REDIRECT))));

		Set<Integer> statuses = ConcurrentHashMap.newKeySet();
		try (ExecutorService executor = Executors.newFixedThreadPool(16)) {
			for (int i = 0; i < 10_000; i++) {
				String address = "10.0." + i / 250 + "." + i % 250;
				executor.execute(() -> statuses.add(registerFrom(address).statusCode()));
			}
		}

		assertThat(statuses).isEqualTo(Set.of(201, 503));
		assertThat(count("oauth_app")).isEqualTo(101);
		HttpResponse<String> full = registerFrom("192.0.2.1");
		assertOAuthError(full, 503, "temporarily_unavailable");
		assertThat(full.headers().allValues("Retry-After")).containsExactly("86400");
		assertThat(mcp(token).statusCode()).isEqualTo(200);
		accessToken(token(exchange(clientId, REDIRECT, code(clientId, REDIRECT))));

		// The next registration cleans up.
		this.clock.set("2026-12-30T18:42:00Z");
		assertThat(registerFrom("192.0.2.1").statusCode()).isEqualTo(201);
		assertThat(count("oauth_app")).isEqualTo(2);
		requestId(authorization(clientId, REDIRECT));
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
