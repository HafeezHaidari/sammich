package sammich.common;

import java.time.Duration;
import java.util.Map;

/** Too many failed attempts. The response tells how long to wait. */
public class RateLimitedException extends ApiException {

	private final long retryAfterSeconds;

	/** @param remaining is rounded up to whole seconds, so that a client never comes back too early */
	public RateLimitedException(Duration remaining) {
		super(ErrorCode.RATE_LIMITED, "Too many failed attempts. Try again later.", Map.of());
		this.retryAfterSeconds = remaining.plusNanos(999_999_999).toSeconds();
	}

	public long getRetryAfterSeconds() {
		return this.retryAfterSeconds;
	}

}
