package sammich.auth;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Makes the valid credential of a request its principal. Without one the request continues, and the
 * permissions decide. Not a bean, because Spring Boot would also register it outside of the
 * security filter chain.
 */
class CredentialFilter extends OncePerRequestFilter {

	private final RequestCredentials credentials;

	private final SecurityErrors errors;

	CredentialFilter(RequestCredentials credentials, SecurityErrors errors) {
		this.credentials = credentials;
		this.errors = errors;
	}

	/** Static files and logging in work with an invalid credential, and need no database query. */
	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return Permissions.isOpen(request);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		Optional<Credential> credential;
		try {
			credential = this.credentials.find(request);
		}
		catch (DataAccessException ex) {
			this.errors.send(request, response, ex);
			return;
		}
		if (credential.isPresent()) {
			if (RequestCredentials.usesCookie(request) && !isSafeWithCookie(request)) {
				this.errors.forbidden(request, response);
				return;
			}
			SecurityContext context = SecurityContextHolder.createEmptyContext();
			context.setAuthentication(new PreAuthenticatedAuthenticationToken(credential.get(), null, List.of()));
			SecurityContextHolder.setContext(context);
		}
		chain.doFilter(request, response);
	}

	/** Another website cannot add this header to a request, although the browser may add the cookie. */
	private static boolean isSafeWithCookie(HttpServletRequest request) {
		return Permissions.method(request).equals(HttpMethod.GET)
				|| "sammich".equals(request.getHeader("X-Requested-With"));
	}

}
