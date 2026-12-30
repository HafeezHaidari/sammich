package sammich.auth;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

/** Rejects requests to /mcp that a browser sends for another website. Not a bean, like {@link CredentialFilter}. */
class OriginFilter extends OncePerRequestFilter {

	private final AllowedOrigins origins;

	private final SecurityErrors errors;

	OriginFilter(AllowedOrigins origins, SecurityErrors errors) {
		this.origins = origins;
		this.errors = errors;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !Permissions.isMcp(request);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		if (!this.origins.allow(request)) {
			this.errors.forbidden(request, response);
			return;
		}
		chain.doFilter(request, response);
	}

}
