package sammich.auth;

import java.net.InetAddress;
import java.util.regex.Pattern;

/** Reads IP addresses strictly and without asking a name server. */
final class IpAddress {

	/** Java alone would also accept short forms, for example 10 for 0.0.0.10. */
	private static final Pattern FORMAT = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}|[0-9A-Fa-f:.]*:[0-9A-Fa-f:.]*");

	private IpAddress() {
	}

	/**
	 * An IPv4 address mapped to IPv6, such as ::ffff:192.0.2.1, becomes a normal IPv4 address.
	 *
	 * @throws IllegalArgumentException if the text is not an IP address
	 */
	static InetAddress parse(String text) {
		if (!FORMAT.matcher(text).matches()) {
			throw new IllegalArgumentException("Not an IP address");
		}
		return InetAddress.ofLiteral(text);
	}

}
