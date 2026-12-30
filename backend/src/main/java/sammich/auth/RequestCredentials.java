package sammich.auth;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import sammich.common.RateLimitedException;

/** Finds the credential of a request, see "Authentication" in docs/ARCHITECTURE.md. */
@Component
class RequestCredentials {

	private static final String INVALID_SESSION = RequestCredentials.class.getName() + ".invalidSession";

	private static final Pattern BEARER = Pattern.compile("Bearer +(\\S+)", Pattern.CASE_INSENSITIVE);

	private final AccessTokenService tokens;

	private final RateLimiter rateLimiter;

	private final ClientAddress clientAddress;

	RequestCredentials(AccessTokenService tokens, RateLimiter rateLimiter, ClientAddress clientAddress) {
		this.tokens = tokens;
		this.rateLimiter = rateLimiter;
		this.clientAddress = clientAddress;
	}

	/** With an Authorization header, even an empty or invalid one, the cookie is ignored. */
	static boolean usesCookie(HttpServletRequest request) {
		return request.getHeader(HttpHeaders.AUTHORIZATION) == null;
	}

	/** Tells whether {@link #find} has checked the cookie of this request, and it is not a valid session. */
	static boolean hasInvalidSession(HttpServletRequest request) {
		return request.getAttribute(INVALID_SESSION) != null;
	}

	/**
	 * Returns nothing if the request has no valid credential. An invalid one counts as a failed
	 * attempt, but not a missing one, or an Authorization header without a bearer token.
	 *
	 * @throws RateLimitedException if the credential is invalid and the address is blocked
	 */
	Optional<Credential> find(HttpServletRequest request) {
		boolean cookie = usesCookie(request);
		List<String> values = cookie ? cookies(request) : bearerTokens(request);
		if (values.stream().allMatch(String::isEmpty)) {
			return Optional.empty();
		}
		// Clients send exactly one credential, so more than one is not valid.
		Optional<Credential> credential = (values.size() != 1) ? Optional.empty()
				: this.tokens.authenticate(values.getFirst())
					.filter((found) -> (found.kind() == TokenKind.SESSION) == cookie);
		if (credential.isEmpty()) {
			if (cookie) {
				request.setAttribute(INVALID_SESSION, true);
			}
			this.rateLimiter.countFailure(this.clientAddress.of(request));
		}
		return credential;
	}

	/** Returns one value per header, which is empty if the header has no bearer token. */
	private static List<String> bearerTokens(HttpServletRequest request) {
		return Collections.list(request.getHeaders(HttpHeaders.AUTHORIZATION)).stream().map((header) -> {
			Matcher matcher = BEARER.matcher(header);
			return matcher.matches() ? matcher.group(1) : "";
		}).toList();
	}

	private static List<String> cookies(HttpServletRequest request) {
		Cookie[] cookies = (request.getCookies() != null) ? request.getCookies() : new Cookie[0];
		return Arrays.stream(cookies)
			.filter((cookie) -> cookie.getName().equals(SessionCookie.NAME))
			.map(Cookie::getValue)
			.toList();
	}

}
