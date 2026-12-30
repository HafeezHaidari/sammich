package sammich.auth;

/** An error in the format of OAuth, for the app itself. {@link OAuthController} answers it. */
class OAuthException extends RuntimeException {

	private final int status;

	private final String error;

	private final Long retryAfterSeconds;

	/**
	 * @param error a code of the standard, such as invalid_grant
	 * @param description fixed text without any input
	 */
	OAuthException(int status, String error, String description) {
		this(status, error, description, null);
	}

	OAuthException(int status, String error, String description, Long retryAfterSeconds) {
		super(description);
		this.status = status;
		this.error = error;
		this.retryAfterSeconds = retryAfterSeconds;
	}

	int getStatus() {
		return this.status;
	}

	String getError() {
		return this.error;
	}

	/** Returns null if waiting does not help. */
	Long getRetryAfterSeconds() {
		return this.retryAfterSeconds;
	}

}
