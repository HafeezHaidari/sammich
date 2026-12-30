package sammich.auth;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class RedirectAddressTests {

	/** Addresses that no app can register. The attacks on registered ones are in {@link OAuthAttackTests}. */
	@ParameterizedTest
	@ValueSource(strings = { "", " ", "javascript:alert(1)", "data:text/html,x", "http://app.example.org/callback",
			"http://localhost.example.org/", "http://127.0.0.2/", "http://127.1/", "http://localhost./", "http://[::2]/",
			"ftp://app.example.org/", "app://callback", "//app.example.org/", "/callback", "https:app.example.org",
			"https:///callback", "https://", "https://user@app.example.org/", "https://user:x@app.example.org/",
			"https://claude.ai@app.example.org/", "http://localhost@app.example.org/", "http://localhost:80@app.example.org/",
			"https://app.example.org/#fragment", "https://app.example.org/#", "https://app.example.org\\@claude.ai/",
			"https://app.example.org/\\", "https://app.example.org/ x", "https://app.example.org/\n",
			"https://app.example.org/\r\nSet-Cookie: x=1", "https://app.example.org/\t", " https://app.example.org/",
			"https://app.example.org:/", "https://app.example.org:0/", "https://app.example.org:65536/",
			"https://app.example.org:x/", "https://app.example.org/%", "https://app.example.org/%zz",
			"https://app.example.org/%0", "https://äpp.example.org/", "https://app.example.org/ä",
			"https://app%2eexample.org/", "https://app.example.org/\u0000", "https://-app.example.org/",
			"https://app.example.org./", "https://[::1", "https://app.example.org/\"", "https://app.example.org/<b>",
			"HTTPS://app.example.org/" })
	void refuses(String address) {
		assertThat(RedirectAddress.parse(address)).isNull();
	}

	@ParameterizedTest
	@CsvSource({ "https://app.example.org, app.example.org, false", "https://APP.Example.org/x, app.example.org, false",
			"https://xn--pp-xka.example.org/a%20b?c=d&e=/?, xn--pp-xka.example.org, false",
			"https://localhost.example.org/, localhost.example.org, false", "http://localhost, localhost, true",
			"http://localhost:1/callback, localhost, true", "http://127.0.0.1:65535/, 127.0.0.1, true",
			"http://[::1]:8080/callback, [::1], true", "https://localhost/callback, localhost, true",
			"https://[2001:db8::1]:8443/, [2001:db8::1], false" })
	void accepts(String address, String host, boolean loopback) {
		RedirectAddress parsed = RedirectAddress.parse(address);

		assertThat(parsed.host()).isEqualTo(host);
		assertThat(parsed.isLoopback()).isEqualTo(loopback);
	}

	@ParameterizedTest
	@CsvSource({ "https://a.example/x, https://a.example/x, true", "https://a.example/x, https://a.example:443/x, false",
			"https://a.example/x, https://a.example, false", "https://a.example, https://a.example/, false",
			"http://localhost:1/x, http://localhost/x, true", "http://localhost/x, http://localhost:9/x, true",
			"http://localhost:1/x, http://localhost:1/y, false", "http://localhost/x, http://127.0.0.1/x, false",
			"http://127.0.0.1:1/x, http://[::1]:1/x, false", "http://localhost/x, https://localhost/x, false",
			"http://localhost/x, http://LOCALHOST/x, false" })
	void comparesExactlyExceptForPortsOnThisDevice(String requested, String registered, boolean matches) {
		assertThat(RedirectAddress.parse(requested).matches(RedirectAddress.parse(registered))).isEqualTo(matches);
	}

	@ParameterizedTest
	@ValueSource(ints = { 2000, 2001 })
	void hasLimitedLength(int length) {
		String start = "https://app.example.org/";

		assertThat(RedirectAddress.parse(start + "x".repeat(length - start.length())) != null).isEqualTo(length <= 2000);
	}

	/** A pattern that calls itself for every character ends the small stack of this thread, and that of requests. */
	@Test
	void longAddressNeedsLittleStack() throws Exception {
		AtomicReference<Object> result = new AtomicReference<>();
		Thread thread = new Thread(null, () -> {
			try {
				result.set(RedirectAddress.parse("https://app.example.org/" + "%41x".repeat(494)).host());
			}
			catch (StackOverflowError ex) {
				result.set(ex);
			}
		}, "small-stack", 256 * 1024);
		thread.start();
		thread.join();

		assertThat(result.get()).isEqualTo("app.example.org");
	}

}
