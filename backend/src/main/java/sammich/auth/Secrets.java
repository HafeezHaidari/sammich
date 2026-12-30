package sammich.auth;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/** Random values that give access, and the hashes that are stored instead of them. */
final class Secrets {

	private static final int RANDOM_BYTES = 32;

	private static final SecureRandom RANDOM = new SecureRandom();

	private Secrets() {
	}

	/** Returns 43 characters that need no encoding in an address. */
	static String random() {
		byte[] bytes = new byte[RANDOM_BYTES];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	static String hash(String secret) {
		return HexFormat.of().formatHex(Sha256.hash(secret));
	}

}
