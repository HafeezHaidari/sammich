package sammich.auth;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpMethod;
import org.springframework.web.servlet.function.HandlerFunction;
import org.springframework.web.servlet.function.RequestPredicate;
import org.springframework.web.servlet.function.RequestPredicates;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerRequest;

/**
 * Lists the routes of a router function, such as "POST /mcp". Fails for conditions other than
 * methods and paths, because a route that is not understood could be unprotected.
 */
final class RouterMappings implements RouterFunctions.Visitor {

	private static final Set<HttpMethod> ALL_METHODS = Set.of(HttpMethod.GET, HttpMethod.HEAD, HttpMethod.POST,
			HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE, HttpMethod.OPTIONS);

	private final Set<String> mappings = new TreeSet<>();

	private final Deque<Condition> outer = new ArrayDeque<>();

	private RouterMappings() {
	}

	/** @param router null if there is none */
	static Set<String> of(RouterFunction<?> router) {
		RouterMappings visitor = new RouterMappings();
		if (router != null) {
			router.accept(visitor);
		}
		return visitor.mappings;
	}

	@Override
	public void route(RequestPredicate predicate, HandlerFunction<?> handler) {
		Condition condition = condition(predicate);
		String path = condition.path;
		Set<HttpMethod> methods = condition.methods;
		// The innermost condition comes first.
		for (Condition around : this.outer) {
			path = around.path + path;
			methods = (methods != null) ? methods : around.methods;
		}
		if (path.isEmpty()) {
			throw new IllegalStateException("Route without a path");
		}
		for (HttpMethod method : (methods != null) ? methods : ALL_METHODS) {
			this.mappings.add(method + " " + path);
		}
	}

	@Override
	public void startNested(RequestPredicate predicate) {
		this.outer.push(condition(predicate));
	}

	@Override
	public void endNested(RequestPredicate predicate) {
		this.outer.pop();
	}

	@Override
	public void resources(Function<ServerRequest, Optional<Resource>> lookupFunction) {
		throw new IllegalStateException("Resources are not supported");
	}

	@Override
	public void attributes(Map<String, Object> attributes) {
	}

	@Override
	public void unknown(RouterFunction<?> routerFunction) {
		throw new IllegalStateException("Unknown router function");
	}

	private static Condition condition(RequestPredicate predicate) {
		Condition condition = new Condition();
		predicate.accept(condition);
		return condition;
	}

	/** Method and path of one predicate. Everything not overridden here is refused. */
	private static final class Condition implements RequestPredicates.Visitor {

		private Set<HttpMethod> methods;

		private String path = "";

		@Override
		public void method(Set<HttpMethod> methods) {
			this.methods = methods;
		}

		@Override
		public void path(String pattern) {
			this.path += pattern;
		}

		@Override
		public void startAnd() {
		}

		@Override
		public void and() {
		}

		@Override
		public void endAnd() {
		}

		@Override
		public void header(String name, String value) {
			throw refused();
		}

		@Override
		public void param(String name, String value) {
			throw refused();
		}

		@Override
		@Deprecated
		public void pathExtension(String extension) {
			throw refused();
		}

		@Override
		public void version(String version) {
			throw refused();
		}

		@Override
		public void startOr() {
			throw refused();
		}

		@Override
		public void or() {
			throw refused();
		}

		@Override
		public void endOr() {
			throw refused();
		}

		@Override
		public void startNegate() {
			throw refused();
		}

		@Override
		public void endNegate() {
			throw refused();
		}

		@Override
		public void unknown(RequestPredicate predicate) {
			throw refused();
		}

		private static IllegalStateException refused() {
			return new IllegalStateException("Only methods and paths are supported");
		}

	}

}
