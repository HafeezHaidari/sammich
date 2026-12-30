package sammich.auth;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;

import sammich.common.ApiException;
import sammich.common.ErrorCode;

/** Answers from filters in the same format as errors from controllers. */
@Component
@ConditionalOnWebApplication
class SecurityErrors {

	private final HandlerExceptionResolver resolver;

	SecurityErrors(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
		this.resolver = resolver;
	}

	/** Does not tell why there is no valid credential. */
	void unauthorized(HttpServletRequest request, HttpServletResponse response) {
		send(request, response, new ApiException(ErrorCode.UNAUTHORIZED, "A valid credential is required.", Map.of()));
	}

	void forbidden(HttpServletRequest request, HttpServletResponse response) {
		send(request, response, new ApiException(ErrorCode.FORBIDDEN, "This request is not allowed.", Map.of()));
	}

	void send(HttpServletRequest request, HttpServletResponse response, Exception ex) {
		this.resolver.resolveException(request, response, null, ex);
	}

}
