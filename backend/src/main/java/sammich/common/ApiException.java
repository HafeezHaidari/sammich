package sammich.common;

import java.util.Map;

/**
 * Thrown by controllers for an error that needs extra properties in the response, for example
 * the candidates of a duplicate. Services do not use it.
 */
public class ApiException extends RuntimeException {

	private final ErrorCode code;

	private final transient Map<String, Object> properties;

	/** @param message shown to the client */
	public ApiException(ErrorCode code, String message, Map<String, Object> properties) {
		super(message);
		this.code = code;
		this.properties = properties;
	}

	public ErrorCode getCode() {
		return this.code;
	}

	public Map<String, Object> getProperties() {
		return this.properties;
	}

}
