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

/** Finds the credential of a request, see "Authentication" in docs/ARCHITECTURE.md. */
@Component
class RequestCredentials {

	private static final Pattern BEARER = Pattern.compile("Bearer +(\\S+)", Pattern.CASE_INSENSITIVE);

	private final AccessTokenService tokens;

	RequestCredentials(AccessTokenService tokens) {
		this.tokens = tokens;
	}

	/** With an Authorization header, even an empty or invalid one, the cookie is ignored. */
	static boolean usesCookie(HttpServletRequest request) {
		return request.getHeader(HttpHeaders.AUTHORIZATION) == null;
	}

	/** Returns nothing if the request has no valid credential. */
	Optional<Credential> find(HttpServletRequest request) {
		if (usesCookie(request)) {
			return cookie(request).flatMap(this.tokens::authenticate)
				.filter((credential) -> credential.kind() == TokenKind.SESSION);
		}
		return bearerToken(request).flatMap(this.tokens::authenticate)
			.filter((credential) -> credential.kind() != TokenKind.SESSION);
	}

	private static Optional<String> bearerToken(HttpServletRequest request) {
		List<String> headers = Collections.list(request.getHeaders(HttpHeaders.AUTHORIZATION));
		if (headers.size() != 1) {
			return Optional.empty();
		}
		Matcher matcher = BEARER.matcher(headers.getFirst());
		return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
	}

	/** Browsers send at most one cookie with this name, so more than one is not valid. */
	private static Optional<String> cookie(HttpServletRequest request) {
		Cookie[] cookies = (request.getCookies() != null) ? request.getCookies() : new Cookie[0];
		List<String> values = Arrays.stream(cookies)
			.filter((cookie) -> cookie.getName().equals(SessionCookie.NAME))
			.map(Cookie::getValue)
			.toList();
		return (values.size() == 1) ? Optional.of(values.getFirst()) : Optional.empty();
	}

}
