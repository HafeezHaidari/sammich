package sammich.auth;

import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** The tests themselves are the trusted proxy. The public address is set too. */
@TestPropertySource(properties = { "SAMMICH_TRUSTED_PROXIES=127.0.0.1, ::1",
		"SAMMICH_PUBLIC_URL=https://Sammich.example.com:443",
		"SAMMICH_ALLOWED_ORIGINS=https://Chat.example.net, http://localhost:6274" })
class ProxyTests extends AuthTests {

	private HttpResponse<String> login(String forwardedFor) {
		return send(withJson(request(LOGIN).header("X-Forwarded-For", forwardedFor), "POST",
				"{\"password\": \"wrong password\"}"));
	}

	private void block(String... addresses) {
		for (int i = 0; i < 10; i++) {
			assertUnauthorized(login(addresses[i % addresses.length]));
		}
	}

	@Test
	void clientsBehindProxyHaveTheirOwnCounters() {
		block("192.0.2.1", "198.51.100.7, 192.0.2.1", "192.0.2.1, 127.0.0.1", "::ffff:192.0.2.1");

		assertRateLimited(login("192.0.2.1"), 900);
		assertRateLimited(login("::ffff:192.0.2.1"), 900);
		assertUnauthorized(login("192.0.2.2"));
		assertUnauthorized(login("192.0.2.1, 192.0.2.3"));
		assertUnauthorized(post(LOGIN, "{\"password\": \"wrong password\"}"));
	}

	@Test
	void addressesOfOneIpv6NetworkShareCounter() {
		block("2001:db8:1:2::1", "2001:db8:1:2::2", "2001:db8:1:2:ffff:ffff:ffff:ffff");

		assertRateLimited(login("2001:db8:1:2:abcd::1"), 900);
		assertUnauthorized(login("2001:db8:1:3::1"));
	}

	@Test
	void ownerCanAllowOrigins() {
		String assistant = credential(TokenKind.ASSISTANT);

		for (String origin : new String[] { "https://chat.example.net", "http://localhost:6274", "https://claude.ai" }) {
			assertProblem(send(withJson(bearer("/mcp", assistant).header("Origin", origin), "POST", "{}")), 400,
					"VALIDATION_FAILED");
		}
		for (String origin : new String[] { "http://chat.example.net", "http://localhost", "http://localhost:6275",
				"https://x.chat.example.net" }) {
			assertProblem(send(withJson(bearer("/mcp", assistant).header("Origin", origin), "POST", "{}")), 403, "FORBIDDEN");
		}
	}

	@Test
	void publicAddressIsAllowedOrigin() {
		String assistant = credential(TokenKind.ASSISTANT);

		assertProblem(send(withJson(bearer("/mcp", assistant).header("Origin", "https://sammich.example.com"), "POST", "{}")),
				400, "VALIDATION_FAILED");
		for (String origin : new String[] { "http://sammich.example.com", "https://sammich.example.com:8443",
				"https://www.sammich.example.com", "https://sammich.example.com.example.org", "https://example.com" }) {
			assertProblem(send(withJson(bearer("/mcp", assistant).header("Origin", origin), "POST", "{}")), 403, "FORBIDDEN");
		}
	}

}
