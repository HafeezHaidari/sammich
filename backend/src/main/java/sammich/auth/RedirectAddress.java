package sammich.auth;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An address that an app gets the answer at. Browsers and libraries read unusual addresses
 * differently, so only plain ones are accepted: everything is ASCII, and what stands between the
 * slashes and the path is really the host.
 */
final class RedirectAddress {

	static final int MAX_LENGTH = 2000;

	/**
	 * No user name, no fragment, no backslash and no space. Only single characters are repeated here,
	 * because Java calls itself for every repetition of a group, and a long address would end the stack.
	 */
	private static final Pattern FORMAT = Pattern.compile("(?<scheme>https?)://"
			+ "(?<host>[A-Za-z0-9](?:[A-Za-z0-9.-]{0,251}[A-Za-z0-9])?|\\[[0-9A-Fa-f:.]{2,45}])"
			+ "(?::(?<port>[1-9][0-9]{0,4}))?"
			+ "(?<rest>(?:/[A-Za-z0-9._~!$&'()*+,;=:@/%-]*)?(?:\\?[A-Za-z0-9._~!$&'()*+,;=:@/?%-]*)?)");

	private static final Pattern INCOMPLETE_ENCODING = Pattern.compile("%(?![0-9A-Fa-f]{2})");

	private static final Pattern LOOPBACK = Pattern.compile("localhost|127\\.0\\.0\\.1|\\[::1]",
			Pattern.CASE_INSENSITIVE);

	private static final int MAX_PORT = 65_535;

	private final String scheme;

	private final String host;

	private final String port;

	private final String rest;

	private RedirectAddress(Matcher matcher) {
		this.scheme = matcher.group("scheme");
		this.host = matcher.group("host");
		this.port = matcher.group("port");
		this.rest = matcher.group("rest");
	}

	/** Returns null if an app must not use this address. */
	static RedirectAddress parse(String address) {
		if (address.length() > MAX_LENGTH) {
			return null;
		}
		Matcher matcher = FORMAT.matcher(address);
		if (!matcher.matches() || INCOMPLETE_ENCODING.matcher(address).find()) {
			return null;
		}
		RedirectAddress parsed = new RedirectAddress(matcher);
		boolean allowed = (parsed.scheme.equals("https") || parsed.isLoopback())
				&& (parsed.port == null || Integer.parseInt(parsed.port) <= MAX_PORT);
		return allowed ? parsed : null;
	}

	/** Tells whether the access goes to a program on the device of the user. */
	boolean isLoopback() {
		return LOOPBACK.matcher(this.host).matches();
	}

	/** The host in lower case, without the port. */
	String host() {
		return this.host.toLowerCase(Locale.ROOT);
	}

	/**
	 * Tells whether a request may use this address when the other one is registered. Programs on a
	 * device get a new port for every login, so only there the port may differ.
	 */
	boolean matches(RedirectAddress registered) {
		return this.scheme.equals(registered.scheme) && this.host.equals(registered.host)
				&& this.rest.equals(registered.rest)
				&& (isLoopback() || String.valueOf(this.port).equals(String.valueOf(registered.port)));
	}

	/** Adds parameters to an address that was accepted before. Those with the value null are left out. */
	static String with(String address, Map<String, String> parameters) {
		StringBuilder result = new StringBuilder(address);
		char separator = address.contains("?") ? '&' : '?';
		for (Map.Entry<String, String> parameter : parameters.entrySet()) {
			if (parameter.getValue() != null) {
				result.append(separator)
					.append(parameter.getKey())
					.append('=')
					.append(URLEncoder.encode(parameter.getValue(), StandardCharsets.UTF_8));
				separator = '&';
			}
		}
		return result.toString();
	}

}
