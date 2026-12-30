package sammich.auth;

import java.net.URI;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

/** The websites whose scripts may send requests to /mcp: AI apps, Sammich itself if its address is set, and those of the owner. */
@Component
class AllowedOrigins {

	static final String VARIABLE = "SAMMICH_PUBLIC_URL";

	static final String ADDITIONAL_VARIABLE = "SAMMICH_ALLOWED_ORIGINS";

	private static final int MAX_PORT = 65_535;

	private final Set<String> origins = new HashSet<>(
			Set.of("https://claude.ai", "https://claude.com", "https://chatgpt.com", "https://gemini.google.com"));

	AllowedOrigins(Environment environment) {
		publicOrigin(environment).ifPresent(this.origins::add);
		this.origins.addAll(additionalOrigins(environment));
	}

	/** Clients that are not browsers usually send no origin. */
	boolean allow(HttpServletRequest request) {
		List<String> headers = Collections.list(request.getHeaders(HttpHeaders.ORIGIN));
		return headers.isEmpty() || headers.size() == 1 && this.origins.contains(headers.getFirst());
	}

	/** Spring Boot reports the exception as a short startup error without a stack trace. */
	static Optional<String> publicOrigin(Environment environment) {
		String value = null;
		try {
			value = environment.getProperty(VARIABLE);
			return Optional.ofNullable(value).map(AllowedOrigins::originOf);
		}
		catch (IllegalArgumentException ex) {
			throw new InvalidConfigurationPropertyValueException(VARIABLE, value, "The environment variable " + VARIABLE
					+ " must be an address such as https://sammich.example.com, without a path or a slash at the end."
					+ " http is allowed only for localhost. Remove the variable if there is no public address."
					+ " See .env.example.");
		}
	}

	static List<String> additionalOrigins(Environment environment) {
		String value = null;
		try {
			value = environment.getProperty(ADDITIONAL_VARIABLE);
			return (value == null) ? List.of()
					: Arrays.stream(value.split(",", -1)).map((entry) -> originOf(entry.strip())).toList();
		}
		catch (IllegalArgumentException ex) {
			throw new InvalidConfigurationPropertyValueException(ADDITIONAL_VARIABLE, value,
					"The environment variable " + ADDITIONAL_VARIABLE + " must be a comma-separated list of addresses such"
							+ " as https://app.example.com, without a path or a slash at the end. http is allowed only for"
							+ " localhost. Remove the variable if there are none. See .env.example.");
		}
	}

	/** Browsers send origins in lower case and without the default port. */
	private static String originOf(String url) {
		URI uri = URI.create(url.toLowerCase(Locale.ROOT));
		String host = uri.getHost();
		int port = uri.getPort();
		boolean https = "https".equals(uri.getScheme());
		if (!https && !("http".equals(uri.getScheme()) && "localhost".equals(host))) {
			throw new IllegalArgumentException("Wrong scheme");
		}
		String withPort = uri.getScheme() + "://" + host + ((port != -1) ? ":" + port : "");
		// Differs if there is anything else: a user, a path, a query, a fragment or an empty port.
		if (host == null || port == 0 || port > MAX_PORT || !withPort.equals(uri.toString())) {
			throw new IllegalArgumentException("Not only an address");
		}
		return (port == (https ? 443 : 80)) ? uri.getScheme() + "://" + host : withPort;
	}

}
