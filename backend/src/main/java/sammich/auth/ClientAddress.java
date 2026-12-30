package sammich.auth;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * Finds the address that failed attempts are counted for, see "Protection against abuse" in
 * docs/ARCHITECTURE.md. This is the only place that reads a forwarded header.
 */
@Component
class ClientAddress {

	private static final String HEADER = "X-Forwarded-For";

	/** An address, optionally with a port. IPv6 with a port needs brackets. */
	private static final Pattern ENTRY = Pattern
		.compile("(?<v4>[0-9.]+)(:\\d{1,5})?|\\[(?<brackets>[^\\[\\]]+)](:\\d{1,5})?|(?<v6>[^\\[\\]]+)");

	private static final int IPV6_NETWORK_BYTES = 8;

	private final TrustedProxies proxies;

	ClientAddress(TrustedProxies proxies) {
		this.proxies = proxies;
	}

	/** Returns the IPv4 address, or the /64 network of the IPv6 address. */
	String of(HttpServletRequest request) {
		// Java adds the network interface to link-local addresses, for example fe80::1%eth0.
		InetAddress connection = IpAddress.parse(request.getRemoteAddr().replaceFirst("%.*", ""));
		if (!this.proxies.contains(connection)) {
			return network(connection);
		}
		return network(forwarded(Collections.list(request.getHeaders(HEADER)), connection));
	}

	/**
	 * Every proxy appends the address it got the request from. So only the right end is reliable, and
	 * whatever is left of the first address that is not a trusted proxy may be forged.
	 */
	private InetAddress forwarded(List<String> headers, InetAddress connection) {
		List<String> entries = Arrays.asList(String.join(",", headers).split(",", -1));
		for (String entry : entries.reversed()) {
			InetAddress address;
			try {
				address = parse(entry.strip());
			}
			catch (IllegalArgumentException ex) {
				return connection;
			}
			if (!this.proxies.contains(address)) {
				return address;
			}
		}
		return connection;
	}

	private static InetAddress parse(String entry) {
		Matcher matcher = ENTRY.matcher(entry);
		if (!matcher.matches()) {
			throw new IllegalArgumentException("Not an address");
		}
		for (String group : List.of("v4", "brackets", "v6")) {
			if (matcher.group(group) != null) {
				return IpAddress.parse(matcher.group(group));
			}
		}
		throw new IllegalStateException();
	}

	private static String network(InetAddress address) {
		byte[] bytes = address.getAddress();
		if (bytes.length == 4) {
			return address.getHostAddress();
		}
		Arrays.fill(bytes, IPV6_NETWORK_BYTES, bytes.length, (byte) 0);
		try {
			return InetAddress.getByAddress(bytes).getHostAddress() + "/64";
		}
		catch (UnknownHostException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
