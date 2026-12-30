package sammich.auth;

import java.util.function.Supplier;

import jakarta.servlet.DispatcherType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.firewall.RequestRejectedHandler;
import org.springframework.security.web.firewall.StrictHttpFirewall;

import sammich.common.RateLimitedException;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
class SecurityConfiguration {

	/** Applies to every request, also on the management port. */
	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, RequestCredentials credentials, RateLimiter rateLimiter,
			ClientAddress clientAddress, AllowedOrigins origins, SecurityErrors errors) {
		return http.sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			// CredentialFilter protects requests with a cookie instead.
			.csrf(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.requestCache(AbstractHttpConfigurer::disable)
			.addFilterBefore(new CredentialFilter(credentials, rateLimiter, clientAddress, errors),
					AnonymousAuthenticationFilter.class)
			// These run only for allowed requests, in this order.
			.addFilterAfter(new OriginFilter(origins, errors), AuthorizationFilter.class)
			.addFilterAfter(new BodySizeFilter(errors), OriginFilter.class)
			.authorizeHttpRequests((requests) -> requests
				// Only the server starts these, for a request that was already checked.
				.dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.ASYNC)
				.permitAll()
				.anyRequest()
				.access(SecurityConfiguration::decide))
			.exceptionHandling((handling) -> handling
				.authenticationEntryPoint((request, response, ex) -> errors.unauthorized(request, response))
				.accessDeniedHandler((request, response, ex) -> errors.forbidden(request, response)))
			.build();
	}

	/** Leaves unusual methods to the permissions, which list the allowed ones. */
	@Bean
	StrictHttpFirewall httpFirewall() {
		StrictHttpFirewall firewall = new StrictHttpFirewall();
		firewall.setUnsafeAllowAnyHttpMethod(true);
		return firewall;
	}

	/**
	 * Answers requests that the firewall rejects, for example because of "//" in the path. The path is
	 * ambiguous, so all of them count as protected.
	 */
	@Bean
	RequestRejectedHandler requestRejectedHandler(RequestCredentials credentials, SecurityErrors errors) {
		return (request, response, ex) -> {
			try {
				if (credentials.find(request).isPresent()) {
					response.sendError(HttpStatus.BAD_REQUEST.value());
				}
				else {
					errors.unauthorized(request, response);
				}
			}
			catch (DataAccessException | RateLimitedException findError) {
				errors.send(request, response, findError);
			}
		};
	}

	private static AuthorizationDecision decide(Supplier<? extends Authentication> authentication,
			RequestAuthorizationContext context) {
		return new AuthorizationDecision(Permissions.isOpen(context.getRequest())
				|| authentication.get().getPrincipal() instanceof Credential credential
						&& Permissions.isAllowed(credential.kind(), context.getRequest()));
	}

}
