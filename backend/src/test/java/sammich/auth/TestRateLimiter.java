package sammich.auth;

import org.springframework.context.ApplicationContext;

/** Lets tests of other packages forget all failed attempts, because the limiter is not public. */
public final class TestRateLimiter {

	private TestRateLimiter() {
	}

	public static void reset(ApplicationContext context) {
		context.getBean(RateLimiter.class).reset();
	}

}
