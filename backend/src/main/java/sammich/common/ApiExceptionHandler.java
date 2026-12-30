package sammich.common;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Turns every error into application/problem+json with a code. As the error page, it also covers
 * errors outside of controllers, for example in a filter.
 */
@RestController
@RestControllerAdvice
class ApiExceptionHandler implements ErrorController {

	private static final Logger logger = LoggerFactory.getLogger(ApiExceptionHandler.class);

	private static final int MAX_CAUSES = 10;

	@ExceptionHandler
	ResponseEntity<ProblemDetail> handle(ValidationException ex) {
		return validationFailed(ex.getErrors());
	}

	@ExceptionHandler
	ResponseEntity<ProblemDetail> handle(NotFoundException ex) {
		return problem(ErrorCode.NOT_FOUND, HttpStatus.NOT_FOUND, ex.getMessage(), Map.of(), HttpHeaders.EMPTY);
	}

	@ExceptionHandler
	ResponseEntity<ProblemDetail> handle(ApiException ex) {
		HttpStatus status = switch (ex.getCode()) {
			case VALIDATION_FAILED -> HttpStatus.BAD_REQUEST;
			case UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
			case FORBIDDEN -> HttpStatus.FORBIDDEN;
			case NOT_FOUND -> HttpStatus.NOT_FOUND;
			case REQUEST_NOT_SUPPORTED -> HttpStatus.METHOD_NOT_ALLOWED;
			case DUPLICATE_PRODUCT, IDEMPOTENCY_CONFLICT -> HttpStatus.CONFLICT;
			case REQUEST_TOO_LARGE -> HttpStatus.CONTENT_TOO_LARGE;
			case RATE_LIMITED -> HttpStatus.TOO_MANY_REQUESTS;
			case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
		};
		HttpHeaders headers = new HttpHeaders();
		if (status == HttpStatus.UNAUTHORIZED) {
			// HTTP requires this header. Browsers do not open a login window for "Bearer".
			headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
		}
		if (ex instanceof RateLimitedException rateLimited) {
			headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(rateLimited.getRetryAfterSeconds()));
		}
		return problem(ex.getCode(), status, ex.getMessage(), ex.getProperties(), headers);
	}

	/** A path variable or query parameter has the wrong type. */
	@ExceptionHandler
	ResponseEntity<ProblemDetail> handle(MethodArgumentTypeMismatchException ex) {
		String message = "has an invalid value";
		if (ex.getRequiredType() == UUID.class) {
			message = "must be a UUID";
		}
		else if (ex.getRequiredType() == Integer.class) {
			message = "must be a whole number";
		}
		return validationFailed(List.of(new InvalidField(ex.getName(), message)));
	}

	/** Tomcat could not decode the query string, for example because of "%zz". */
	@ExceptionHandler
	ResponseEntity<ProblemDetail> handle(InvalidParameterException ex) {
		return forStatus(HttpStatus.BAD_REQUEST, HttpHeaders.EMPTY);
	}

	@ExceptionHandler
	ResponseEntity<ProblemDetail> handle(Exception ex) {
		if (ex instanceof ErrorResponse response && !response.getStatusCode().is5xxServerError()) {
			return forStatus(response.getStatusCode(), response.getHeaders());
		}
		logger.error("Unexpected error: {}", describe(ex));
		return forStatus(HttpStatus.INTERNAL_SERVER_ERROR, HttpHeaders.EMPTY);
	}

	/** The servlet container forwards errors to this path. Without a status it was requested directly. */
	@RequestMapping("${server.error.path:/error}")
	ResponseEntity<ProblemDetail> errorPage(HttpServletRequest request) {
		Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
		return forStatus(HttpStatusCode.valueOf((status instanceof Integer value) ? value : 404), HttpHeaders.EMPTY);
	}

	/** Uses fixed messages, because those of the framework can contain input or class names. */
	private static ResponseEntity<ProblemDetail> forStatus(HttpStatusCode status, HttpHeaders headers) {
		return switch (status.value()) {
			case 404 -> problem(ErrorCode.NOT_FOUND, status, "This path does not exist.", Map.of(), headers);
			case 405 -> problem(ErrorCode.REQUEST_NOT_SUPPORTED, status, "This path does not support the method.",
					Map.of(), headers);
			case 406 -> problem(ErrorCode.REQUEST_NOT_SUPPORTED, status, "Responses are only available as JSON.",
					Map.of(), headers);
			case 413 -> problem(ErrorCode.REQUEST_TOO_LARGE, status, "The request is too large.", Map.of(), headers);
			case 415 -> problem(ErrorCode.REQUEST_NOT_SUPPORTED, status, "The request body must be sent as JSON.",
					Map.of(), headers);
			default -> status.is4xxClientError()
					? validationFailed(List.of(new InvalidField(null, "The request is not valid.")))
					: problem(ErrorCode.INTERNAL_ERROR, HttpStatus.INTERNAL_SERVER_ERROR,
							"An unexpected error occurred.", Map.of(), headers);
		};
	}

	private static ResponseEntity<ProblemDetail> validationFailed(List<InvalidField> errors) {
		return problem(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST, "The request is not valid.",
				Map.of("errors", errors), HttpHeaders.EMPTY);
	}

	private static ResponseEntity<ProblemDetail> problem(ErrorCode code, HttpStatusCode status, String detail,
			Map<String, Object> properties, HttpHeaders headers) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setProperty("code", code);
		properties.forEach(problem::setProperty);
		return ResponseEntity.status(status)
			.headers(headers)
			.contentType(MediaType.APPLICATION_PROBLEM_JSON)
			.body(problem);
	}

	/**
	 * Describes an exception without its message, because messages can contain names and values.
	 * Class names, SQL states and stack frames are enough to find the place.
	 */
	private static String describe(Throwable throwable) {
		StringBuilder text = new StringBuilder();
		Throwable current = throwable;
		for (int i = 0; current != null && i < MAX_CAUSES; i++) {
			text.append((i == 0) ? "" : "\nCaused by: ").append(current.getClass().getName());
			if (current instanceof SQLException sqlException) {
				text.append(" (SQL state ").append(sqlException.getSQLState()).append(')');
			}
			for (StackTraceElement frame : current.getStackTrace()) {
				text.append("\n\tat ").append(frame);
			}
			current = current.getCause();
		}
		return text.toString();
	}

}
