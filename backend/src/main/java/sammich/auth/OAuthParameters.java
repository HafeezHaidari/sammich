package sammich.auth;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The parameters of a request in the format of forms. The standard ignores unknown ones, treats empty
 * ones as missing, and forbids that one is sent twice.
 */
final class OAuthParameters {

	private final Map<String, List<String>> values;

	private OAuthParameters(Map<String, List<String>> values) {
		this.values = values;
	}

	/** Reads only these names, because the server may refuse to list strange ones. */
	static OAuthParameters ofQuery(HttpServletRequest request, List<String> names) {
		Map<String, List<String>> values = new HashMap<>();
		for (String name : names) {
			String[] found = request.getParameterValues(name);
			if (found != null) {
				values.put(name, List.of(found));
			}
		}
		return new OAuthParameters(values);
	}

	/**
	 * Reads the body alone, so that a code or a secret in the address is never accepted.
	 *
	 * @throws IllegalArgumentException if the body is not a form
	 */
	static OAuthParameters ofForm(InputStream body) throws IOException {
		Map<String, List<String>> values = new HashMap<>();
		for (String pair : new String(body.readAllBytes(), StandardCharsets.UTF_8).split("&")) {
			String[] parts = pair.split("=", 2);
			values.computeIfAbsent(decode(parts[0]), (name) -> new ArrayList<>())
				.add((parts.length == 2) ? decode(parts[1]) : "");
		}
		return new OAuthParameters(values);
	}

	static String decode(String text) {
		return URLDecoder.decode(text, StandardCharsets.UTF_8);
	}

	/** Returns null if the parameter is missing, empty or repeated. */
	String get(String name) {
		List<String> found = this.values.getOrDefault(name, List.of());
		return (found.size() == 1 && !found.getFirst().isEmpty()) ? found.getFirst() : null;
	}

	boolean hasRepeated(List<String> names) {
		return names.stream().anyMatch((name) -> this.values.getOrDefault(name, List.of()).size() > 1);
	}

}
