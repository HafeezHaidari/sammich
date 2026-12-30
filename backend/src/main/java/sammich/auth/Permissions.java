package sammich.auth;

import java.util.List;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static sammich.auth.TokenKind.ASSISTANT;
import static sammich.auth.TokenKind.SESSION;
import static sammich.auth.TokenKind.SHORTCUT;
import static sammich.auth.TokenKind.WIDGET;

/**
 * Who may do what: the token column of the REST table in docs/ARCHITECTURE.md. Below /api/,
 * everything that is not listed here is forbidden. Paths are matched like those of controllers, so
 * an encoded path cannot slip through.
 */
final class Permissions {

	private static final RequestMatcher LOGIN = path("/api/v1/auth/login");

	/** Apps call these without a login. The endpoints check them themselves. */
	private static final RequestMatcher OAUTH = new OrRequestMatcher(path("/oauth/register"), path("/oauth/token"));

	private static final RequestMatcher MCP = path("/mcp/**");

	private static final RequestMatcher PROTECTED = new OrRequestMatcher(path("/api/**"), MCP);

	private static final List<Rule> RULES = List.of(
			rule(GET, "/api/v1/summary/today", WIDGET, SHORTCUT, SESSION),
			rule(GET, "/api/v1/days/{date}", SESSION),
			rule(GET, "/api/v1/days", SESSION),
			rule(POST, "/api/v1/meals", SHORTCUT, SESSION),
			rule(PATCH, "/api/v1/entries/{id}", SESSION),
			rule(DELETE, "/api/v1/entries/{id}", SESSION),
			rule(GET, "/api/v1/products", SHORTCUT, SESSION),
			rule(GET, "/api/v1/products/{id}", SHORTCUT, SESSION),
			rule(POST, "/api/v1/products", SESSION),
			rule(PUT, "/api/v1/products/{id}", SESSION),
			rule(GET, "/api/v1/targets", SESSION),
			rule(PUT, "/api/v1/targets", SESSION),
			rule(GET, "/api/v1/targets/history", SESSION),
			rule(DELETE, "/api/v1/targets/{date}", SESSION),
			rule(POST, "/api/v1/auth/logout", SESSION),
			rule(GET, "/api/v1/tokens", SESSION),
			rule(POST, "/api/v1/tokens", SESSION),
			rule(DELETE, "/api/v1/tokens/{id}", SESSION),
			rule(GET, "/api/v1/connections/{id}", SESSION),
			rule(POST, "/api/v1/connections/{id}", SESSION));

	private Permissions() {
	}

	private record Rule(HttpMethod method, RequestMatcher path, Set<TokenKind> kinds) {
	}

	/** Tells whether the request needs no credential: logging in, reading static files, and OAuth. */
	static boolean isOpen(HttpServletRequest request) {
		if (PROTECTED.matches(request)) {
			return isLogin(request);
		}
		return method(request).equals(GET) || method(request).equals(POST) && OAUTH.matches(request);
	}

	static boolean isLogin(HttpServletRequest request) {
		return method(request).equals(POST) && LOGIN.matches(request);
	}

	static boolean isMcp(HttpServletRequest request) {
		return MCP.matches(request);
	}

	static boolean isAllowed(TokenKind kind, HttpServletRequest request) {
		if (isMcp(request)) {
			return kind == ASSISTANT;
		}
		return RULES.stream()
			.anyMatch((rule) -> rule.kinds().contains(kind) && rule.method().equals(method(request))
					&& rule.path().matches(request));
	}

	/** Spring answers HEAD wherever it answers GET, so both have the same permissions. */
	static HttpMethod method(HttpServletRequest request) {
		HttpMethod method = HttpMethod.valueOf(request.getMethod());
		return method.equals(HttpMethod.HEAD) ? GET : method;
	}

	private static Rule rule(HttpMethod method, String path, TokenKind... kinds) {
		return new Rule(method, path(path), Set.of(kinds));
	}

	private static RequestMatcher path(String pattern) {
		return PathPatternRequestMatcher.withDefaults().matcher(pattern);
	}

}
