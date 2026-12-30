package sammich.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.function.BooleanSupplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import sammich.common.RateLimitedException;

/**
 * Counts failed attempts per client address, see "Protection against abuse" in docs/ARCHITECTURE.md.
 * The addresses come from {@link ClientAddress}. A restart forgets them.
 */
@Component
class RateLimiter {

	static final int MAX_FAILURES = 10;

	static final Duration WINDOW = Duration.ofMinutes(15);

	static final int MAX_ADDRESSES = 10_000;

	private static final Logger logger = LoggerFactory.getLogger(RateLimiter.class);

	/** Ordered by the first failure. All windows have the same length, so the first entry expires first. */
	private final LinkedHashMap<String, Failures> failures = new LinkedHashMap<>();

	private final Clock clock;

	private final int maxFailures;

	private final Duration window;

	private final String description;

	@Autowired
	RateLimiter(Clock clock) {
		this(clock, MAX_FAILURES, WINDOW, "failed attempts");
	}

	/**
	 * For another limit with its own counters.
	 *
	 * @param description what is counted, for the log
	 */
	RateLimiter(Clock clock, int maxFailures, Duration window, String description) {
		this.clock = clock;
		this.maxFailures = maxFailures;
		this.window = window;
		this.description = description;
	}

	private record Failures(int count, Instant expiresAt) {
	}

	synchronized void throwIfBlocked(String address) {
		Instant now = this.clock.instant();
		removeExpired(now);
		Failures current = this.failures.get(address);
		if (current != null && current.count() >= this.maxFailures) {
			throw new RateLimitedException(Duration.between(now, current.expiresAt()));
		}
	}

	/**
	 * Runs the check unless the address is blocked, and counts it if it fails. No other attempt can
	 * come in between, so simultaneous guesses cannot exceed the limit. The check must be fast.
	 */
	synchronized boolean attempt(String address, BooleanSupplier check) {
		throwIfBlocked(address);
		if (check.getAsBoolean()) {
			return true;
		}
		Failures current = this.failures.get(address);
		if (current == null) {
			if (this.failures.size() >= MAX_ADDRESSES) {
				this.failures.pollFirstEntry();
			}
			current = new Failures(0, this.clock.instant().plus(this.window));
		}
		Failures updated = new Failures(current.count() + 1, current.expiresAt());
		this.failures.put(address, updated);
		if (updated.count() == this.maxFailures) {
			logger.warn("Blocked {} after too many {}", address, this.description);
		}
		return false;
	}

	/** Counts an attempt that has already failed. */
	void countFailure(String address) {
		attempt(address, () -> false);
	}

	/** For tests. */
	synchronized int size() {
		return this.failures.size();
	}

	/** For tests. */
	synchronized void reset() {
		this.failures.clear();
	}

	private void removeExpired(Instant now) {
		Iterator<Failures> oldest = this.failures.values().iterator();
		while (oldest.hasNext() && !oldest.next().expiresAt().isAfter(now)) {
			oldest.remove();
		}
	}

}
