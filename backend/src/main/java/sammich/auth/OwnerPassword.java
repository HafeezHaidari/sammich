package sammich.auth;

import java.security.MessageDigest;

import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;
import org.springframework.stereotype.Component;

import sammich.common.Texts;

/** The password for the dashboard. */
@Component
class OwnerPassword {

	static final String VARIABLE = "SAMMICH_OWNER_PASSWORD";

	static final int MIN_LENGTH = 12;

	private final byte[] hash;

	OwnerPassword(ConfigurableEnvironment environment) {
		this.hash = Sha256.hash(read(environment));
	}

	/** Takes the same time for every wrong password. Hashing first also hides the length. */
	boolean matches(String password) {
		return MessageDigest.isEqual(this.hash, Sha256.hash(password));
	}

	/**
	 * Reads the property sources directly. {@link ConfigurableEnvironment#getProperty} would replace
	 * placeholders such as ${x} in the password, and quote the password in the error if it cannot.
	 */
	static String read(ConfigurableEnvironment environment) {
		for (PropertySource<?> source : environment.getPropertySources()) {
			Object value = source.getProperty(VARIABLE);
			if (value != null) {
				String password = value.toString();
				if (Texts.trim(password).isEmpty() || Texts.length(password) < MIN_LENGTH) {
					break;
				}
				return password;
			}
		}
		throw new InvalidOwnerPasswordException();
	}

}
