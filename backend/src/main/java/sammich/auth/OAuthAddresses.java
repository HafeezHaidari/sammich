package sammich.auth;

import java.util.Optional;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import sammich.common.NotFoundException;

/**
 * The public addresses of OAuth. They come only from SAMMICH_PUBLIC_URL and never from a request.
 * Without it, OAuth does not exist.
 */
@Component
class OAuthAddresses {

	static final String SCOPE = "diary";

	static final String RESOURCE_METADATA_PATH = "/.well-known/oauth-protected-resource/mcp";

	private final Optional<String> publicAddress;

	OAuthAddresses(Environment environment) {
		this.publicAddress = AllowedOrigins.publicOrigin(environment);
	}

	/** @throws NotFoundException if OAuth is not available */
	String issuer() {
		return this.publicAddress.orElseThrow(() -> new NotFoundException("This path does not exist."));
	}

	/** The only thing that a token of OAuth is for. */
	String resource() {
		return issuer() + "/mcp";
	}

	/** Returns what a client needs to start a login: the header WWW-Authenticate of a 401 of /mcp. */
	String challenge() {
		return this.publicAddress
			.map((address) -> "Bearer resource_metadata=\"" + address + RESOURCE_METADATA_PATH + "\", scope=\"" + SCOPE
					+ "\"")
			.orElse("Bearer");
	}

}
