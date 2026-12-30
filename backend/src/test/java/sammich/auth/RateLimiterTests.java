package sammich.auth;

import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import sammich.TestClock;
import sammich.common.RateLimitedException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

@ExtendWith(OutputCaptureExtension.class)
class RateLimiterTests {

	private static final String ADDRESS = "192.0.2.1";

	private final TestClock clock = new TestClock();

	private final RateLimiter limiter = new RateLimiter(this.clock);

	@BeforeEach
	void setClock() {
		this.clock.set("2026-12-29T18:00:00Z");
	}

	private void fail(String address, int times) {
		for (int i = 0; i < times; i++) {
			this.limiter.countFailure(address);
		}
	}

	private void assertBlocked(String address, long seconds) {
		assertThatExceptionOfType(RateLimitedException.class).isThrownBy(() -> this.limiter.throwIfBlocked(address))
			.satisfies((ex) -> assertThat(ex.getRetryAfterSeconds()).isEqualTo(seconds));
	}

	@Test
	void blocksAfterTenFailuresUntil15MinutesAfterFirst() {
		fail(ADDRESS, 1);
		this.clock.set("2026-12-29T18:10:00Z");
		fail(ADDRESS, 8);
		assertThatCode(() -> this.limiter.throwIfBlocked(ADDRESS)).doesNotThrowAnyException();
		fail(ADDRESS, 1);

		assertBlocked(ADDRESS, 300);
		assertThatExceptionOfType(RateLimitedException.class).isThrownBy(() -> fail(ADDRESS, 1));
		this.clock.set("2026-12-29T18:14:59.999999999Z");
		assertBlocked(ADDRESS, 1);
		this.clock.set("2026-12-29T18:15:00Z");
		assertThatCode(() -> fail(ADDRESS, 10)).doesNotThrowAnyException();
		assertBlocked(ADDRESS, 900);
	}

	@Test
	void failuresAreForgottenWithTheirWindow() {
		fail(ADDRESS, 9);
		this.clock.set("2026-12-29T18:15:00Z");
		fail(ADDRESS, 9);

		assertThatCode(() -> this.limiter.throwIfBlocked(ADDRESS)).doesNotThrowAnyException();
	}

	@Test
	void blockedAddressIsNotChecked() {
		fail(ADDRESS, 10);

		assertThatExceptionOfType(RateLimitedException.class).isThrownBy(() -> this.limiter.attempt(ADDRESS, () -> {
			throw new AssertionError("must not run");
		}));
	}

	/** The slow check gives all attempts the time to overtake each other, if they could. */
	@Test
	void simultaneousFailuresDoNotExceedLimit() throws Exception {
		AtomicInteger checks = new AtomicInteger();
		Callable<Boolean> attempt = () -> {
			try {
				return this.limiter.attempt(ADDRESS, () -> {
					checks.incrementAndGet();
					LockSupport.parkNanos(5_000_000);
					return false;
				});
			}
			catch (RateLimitedException ex) {
				return null;
			}
		};
		try (ExecutorService executor = Executors.newFixedThreadPool(50)) {
			for (Future<Boolean> result : executor.invokeAll(Collections.nCopies(50, attempt))) {
				result.get();
			}
		}

		assertThat(checks).hasValue(10);
	}

	@Test
	void sizeIsLimitedAndFirstToExpireIsRemoved() {
		fail("first", 10);
		this.clock.set("2026-12-29T18:01:00Z");
		fail("second", 10);
		for (int i = 0; i < RateLimiter.MAX_ADDRESSES - 2; i++) {
			fail("address " + i, 1);
		}
		assertThat(this.limiter.size()).isEqualTo(10_000);
		assertBlocked("first", 840);

		// A known address needs no space.
		fail("address 0", 1);
		assertBlocked("first", 840);
		fail("one more", 1);

		assertThat(this.limiter.size()).isEqualTo(10_000);
		assertThatCode(() -> this.limiter.throwIfBlocked("first")).doesNotThrowAnyException();
		assertBlocked("second", 900);
		for (int i = 0; i < 5_000; i++) {
			fail("other " + i, 1);
			assertThat(this.limiter.size()).isLessThanOrEqualTo(10_000);
		}
	}

	@Test
	void expiredAddressesAreRemoved() {
		fail("a", 1);
		fail("b", 10);
		this.clock.set("2026-12-29T18:15:00Z");
		fail("c", 1);

		assertThat(this.limiter.size()).isEqualTo(1);
	}

	@Test
	void logsOneLinePerBlock(CapturedOutput output) {
		fail(ADDRESS, 9);
		assertThat(output).doesNotContain(ADDRESS);
		fail(ADDRESS, 1);
		for (int i = 0; i < 5; i++) {
			assertBlocked(ADDRESS, 900);
		}

		assertThat(output.getAll().lines().filter((line) -> line.contains(ADDRESS))).singleElement()
			.asString()
			.endsWith("Blocked 192.0.2.1 after too many failed attempts");
	}

}
