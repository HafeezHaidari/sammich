package sammich.product;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;

/** Limits the requests to Open Food Facts for the whole application. A restart forgets them. */
class LookupLimiter {

	private static final int MAX_REQUESTS = 10;

	private static final Duration WINDOW = Duration.ofMinutes(1);

	private final Clock clock;

	/** Times of the last requests, at most {@link #MAX_REQUESTS}. */
	private final Deque<Instant> requests = new ArrayDeque<>();

	/** When the server asked for fewer requests, or null. */
	private Instant refusedAt;

	LookupLimiter(Clock clock) {
		this.clock = clock;
	}

	/** Counts a request, or returns false if none may be sent now. */
	synchronized boolean tryRequest() {
		Instant now = this.clock.instant();
		this.requests.removeIf((time) -> !isWithinWindow(time, now));
		if (this.requests.size() >= MAX_REQUESTS
				|| (this.refusedAt != null && isWithinWindow(this.refusedAt, now))) {
			return false;
		}
		this.requests.add(now);
		return true;
	}

	/** Starts a pause. */
	synchronized void refused() {
		this.refusedAt = this.clock.instant();
	}

	/** A time in the future means that the clock was corrected. It must not block for longer than the window. */
	private static boolean isWithinWindow(Instant time, Instant now) {
		return !time.isAfter(now) && time.plus(WINDOW).isAfter(now);
	}

}
