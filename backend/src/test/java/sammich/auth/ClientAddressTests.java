package sammich.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientAddressTests {

	private static final String PROXY = "10.0.0.1";

	/** The second proxy is a range, the third one uses IPv6. */
	private static final String PROXIES = "10.0.0.1, 172.16.0.0/12,2001:db8:ffff::/48";

	private static String address(String proxies, String connection, String... headers) {
		MockEnvironment environment = new MockEnvironment();
		if (proxies != null) {
			environment.setProperty("SAMMICH_TRUSTED_PROXIES", proxies);
		}
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRemoteAddr(connection);
		for (String header : headers) {
			request.addHeader("X-Forwarded-For", header);
		}
		return new ClientAddress(new TrustedProxies(environment)).of(request);
	}

	@Test
	void ignoresHeaderWithoutTrustedProxy() {
		assertThat(address(null, "192.0.2.1", "198.51.100.1")).isEqualTo("192.0.2.1");
		assertThat(address(null, "127.0.0.1", "198.51.100.1")).isEqualTo("127.0.0.1");
		// A proxy is configured, but the connection does not come from it.
		assertThat(address(PROXIES, "192.0.2.1", "198.51.100.1")).isEqualTo("192.0.2.1");
		assertThat(address(PROXIES, "192.0.2.1", PROXY)).isEqualTo("192.0.2.1");
	}

	@Test
	void ignoresOtherForwardedHeaders() {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRemoteAddr(PROXY);
		for (String header : new String[] { "X-Real-IP", "CF-Connecting-IP", "True-Client-IP", "X-Client-IP" }) {
			request.addHeader(header, "198.51.100.1");
		}
		request.addHeader("Forwarded", "for=198.51.100.1");
		MockEnvironment environment = new MockEnvironment().withProperty("SAMMICH_TRUSTED_PROXIES", PROXIES);

		assertThat(new ClientAddress(new TrustedProxies(environment)).of(request)).isEqualTo(PROXY);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			// one proxy, two proxies
			"192.0.2.1 | 192.0.2.1", "192.0.2.1, 172.20.0.5 | 192.0.2.1", "192.0.2.1,2001:db8:ffff::7,172.20.0.5 | 192.0.2.1",
			// forged entries left of the real one, also malformed ones and trusted addresses
			"198.51.100.1, 192.0.2.1 | 192.0.2.1", "10.0.0.1, 192.0.2.1, 172.20.0.5 | 192.0.2.1",
			"x, , 192.0.2.1 | 192.0.2.1",
			// ports
			"192.0.2.1:51234 | 192.0.2.1", "[2001:db8:1:2:3::4]:443 | 2001:db8:1:2:0:0:0:0/64",
			"192.0.2.1, 172.20.0.5:80 | 192.0.2.1",
			// IPv6
			"2001:db8:1:2:3::4 | 2001:db8:1:2:0:0:0:0/64", "[2001:db8:1:2::9] | 2001:db8:1:2:0:0:0:0/64",
			"::ffff:192.0.2.1 | 192.0.2.1", "192.0.2.1, ::ffff:10.0.0.1 | 192.0.2.1" })
	void findsClientBehindProxies(String header, String expected) {
		assertThat(address(PROXIES, PROXY, header)).isEqualTo(expected);
	}

	@Test
	void joinsSeveralHeaderLines() {
		assertThat(address(PROXIES, PROXY, "198.51.100.1", "192.0.2.1, 172.20.0.5", "172.20.0.6")).isEqualTo("192.0.2.1");
		assertThat(address(PROXIES, PROXY, "192.0.2.1", "198.51.100.1")).isEqualTo("198.51.100.1");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", " ", ",", "192.0.2.1,", "192.0.2.1, ,172.20.0.5", "unknown", "_hidden", "example.com",
			"192.0.2", "3221225985", "192.0.2.256", "192.0.2.1:", "192.0.2.1:x", "192.0.2.1 198.51.100.1", "[192.0.2.1",
			"2001:db8:::1", "2001:db8::1%eth0", "[]", ":", "\"192.0.2.1\"", "192.0.2.1, x, 172.20.0.5",
			// only trusted proxies
			"10.0.0.1", "172.20.0.5, 10.0.0.1", "2001:db8:ffff:1::1" })
	void usesConnectionIfHeaderDoesNotHelp(String header) {
		assertThat(address(PROXIES, PROXY, header)).isEqualTo(PROXY);
	}

	@Test
	void usesConnectionIfHeaderIsMissing() {
		assertThat(address(PROXIES, PROXY)).isEqualTo(PROXY);
	}

	@Test
	void groupsConnectionsToo() {
		assertThat(address(null, "2001:db8:1:2:3:4:5:6")).isEqualTo("2001:db8:1:2:0:0:0:0/64");
		assertThat(address(null, "2001:db8:1:3:3:4:5:6")).isEqualTo("2001:db8:1:3:0:0:0:0/64");
		assertThat(address(null, "0:0:0:0:0:ffff:c000:201")).isEqualTo("192.0.2.1");
		assertThat(address(null, "fe80:0:0:0:1:2:3:4%eth0")).isEqualTo("fe80:0:0:0:0:0:0:0/64");
	}

	@ParameterizedTest
	@CsvSource({ "10.1.2.0/23, 10.1.3.255, true", "10.1.2.0/23, 10.1.4.0, false", "10.1.2.0/23, 10.1.1.255, false",
			"0.0.0.0/0, 192.0.2.1, true", "0.0.0.0/0, 2001:db8::1, false", "192.0.2.1/32, 192.0.2.1, true",
			"192.0.2.1/32, 192.0.2.2, false", "2001:db8::/33, 2001:db8:7fff::1, true", "2001:db8::/33, 2001:db8:8000::1, false",
			"::1, 0:0:0:0:0:0:0:1, true" })
	void matchesRanges(String range, String address, boolean expected) {
		MockEnvironment environment = new MockEnvironment().withProperty("SAMMICH_TRUSTED_PROXIES", range);

		assertThat(new TrustedProxies(environment).contains(IpAddress.parse(address))).isEqualTo(expected);
	}

}
