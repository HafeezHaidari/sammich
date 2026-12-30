package sammich.auth;

import java.math.BigInteger;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** The proxies whose X-Forwarded-For header is trusted. None if the variable is not set. */
@Component
class TrustedProxies {

	static final String VARIABLE = "SAMMICH_TRUSTED_PROXIES";

	private final List<Range> ranges;

	TrustedProxies(Environment environment) {
		this.ranges = read(environment);
	}

	/** Addresses with the same first bits. A single address is a range with all bits. */
	private record Range(int addressBits, int prefix, BigInteger network) {

		static Range parse(String text) {
			String[] parts = text.split("/", -1);
			InetAddress address = IpAddress.parse(parts[0]);
			int bits = address.getAddress().length * 8;
			if (parts.length > 2 || parts.length == 2 && !parts[1].matches("\\d{1,3}")) {
				throw new IllegalArgumentException("Not a range");
			}
			int prefix = (parts.length == 2) ? Integer.parseInt(parts[1]) : bits;
			if (prefix > bits) {
				throw new IllegalArgumentException("Prefix too long");
			}
			BigInteger value = new BigInteger(1, address.getAddress());
			BigInteger network = value.shiftRight(bits - prefix);
			if (!network.shiftLeft(bits - prefix).equals(value)) {
				throw new IllegalArgumentException("Not the first address of the range");
			}
			return new Range(bits, prefix, network);
		}

		boolean contains(InetAddress address) {
			byte[] bytes = address.getAddress();
			return bytes.length * 8 == this.addressBits
					&& new BigInteger(1, bytes).shiftRight(this.addressBits - this.prefix).equals(this.network);
		}

	}

	boolean contains(InetAddress address) {
		return this.ranges.stream().anyMatch((range) -> range.contains(address));
	}

	/** Spring Boot reports the exception as a short startup error without a stack trace. */
	static List<Range> read(Environment environment) {
		String value = null;
		try {
			value = environment.getProperty(VARIABLE);
			List<Range> ranges = new ArrayList<>();
			if (value != null) {
				for (String entry : value.split(",", -1)) {
					ranges.add(Range.parse(entry.strip()));
				}
			}
			return ranges;
		}
		catch (IllegalArgumentException ex) {
			throw new InvalidConfigurationPropertyValueException(VARIABLE, value, "The environment variable " + VARIABLE
					+ " must be a comma-separated list of IP addresses or ranges such as 192.0.2.1,10.0.0.0/8."
					+ " A range starts with its first address. Remove the variable if there is no proxy."
					+ " See .env.example.");
		}
	}

}
