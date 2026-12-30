package sammich.auth;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;

import sammich.common.ApiException;
import sammich.common.ErrorCode;
import sammich.common.UnauthorizedException;

/** Answers from filters in the same format as errors from controllers. */
@Component
@ConditionalOnWebApplication
class SecurityErrors {

	private final HandlerExceptionResolver resolver;

	private final OAuthAddresses addresses;

	SecurityErrors(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver,
			OAuthAddresses addresses) {
		this.resolver = resolver;
		this.addresses = addresses;
	}

	/** Does not tell why there is no valid credential. Only for /mcp, apps learn how to get one. */
	void unauthorized(HttpServletRequest request, HttpServletResponse response) {
		send(request, response, new UnauthorizedException("A valid credential is required.",
				Permissions.isMcp(request) ? this.addresses.challenge() : "Bearer"));
	}

	void forbidden(HttpServletRequest request, HttpServletResponse response) {
		send(request, response, new ApiException(ErrorCode.FORBIDDEN, "This request is not allowed.", Map.of()));
	}

	/**
	 * Also removes the cookie of an invalid session, so that the browser sends it only once. Other errors, such as a
	 * failed query, say nothing about the session and must not log the owner out.
	 */
	void send(HttpServletRequest request, HttpServletResponse response, Exception ex) {
		if (ex instanceof ApiException error
				&& (error.getCode() == ErrorCode.UNAUTHORIZED || error.getCode() == ErrorCode.RATE_LIMITED)
				&& RequestCredentials.hasInvalidSession(request)) {
			response.addHeader(HttpHeaders.SET_COOKIE, SessionCookie.removal());
		}
		this.resolver.resolveException(request, response, null, ex);
	}

}
