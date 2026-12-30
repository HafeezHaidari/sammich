package sammich.auth;

import java.util.List;
import java.util.UUID;

/**
 * A registered app. Everybody can register one, so nothing in it is proven.
 *
 * @param name null if the app has not given one
 * @param secretHash null for an app without a secret
 */
record OAuthApp(UUID id, String name, String secretHash, List<String> redirectUris) {

	boolean mayUse(RedirectAddress address) {
		return this.redirectUris.stream().map(RedirectAddress::parse).anyMatch(address::matches);
	}

}
