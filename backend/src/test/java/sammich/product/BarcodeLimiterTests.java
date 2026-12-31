package sammich.product;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;

import org.junit.jupiter.api.Test;

import sammich.TestClock;

import static org.assertj.core.api.Assertions.assertThat;

class BarcodeLimiterTests {

	private final TestClock clock = new TestClock();

	private final LookupLimiter limiter = new LookupLimiter(this.clock);

	@Test
	void allowsTenRequestsInEveryMinute() {
		this.clock.set("2026-12-29T18:00:00Z");
		assertThat(this.limiter.tryRequest()).isTrue();
		this.clock.set("2026-12-29T18:00:50Z");
		for (int i = 0; i < 9; i++) {
			assertThat(this.limiter.tryRequest()).isTrue();
		}
		assertThat(this.limiter.tryRequest()).isFalse();
		this.clock.set("2026-12-29T18:00:59.999Z");
		assertThat(this.limiter.tryRequest()).isFalse();
		// Only the first one is a minute old. Refused requests do not count.
		this.clock.set("2026-12-29T18:01:00Z");
		assertThat(this.limiter.tryRequest()).isTrue();
		assertThat(this.limiter.tryRequest()).isFalse();
	}

	@Test
	void pausesForOneMinute() {
		this.clock.set("2026-12-29T18:00:00Z");
		this.limiter.refused();
		assertThat(this.limiter.tryRequest()).isFalse();
		this.clock.set("2026-12-29T18:00:59Z");
		assertThat(this.limiter.tryRequest()).isFalse();
		this.clock.set("2026-12-29T18:01:00Z");
		assertThat(this.limiter.tryRequest()).isTrue();
	}

	@Test
	void correctedClockDoesNotBlock() {
		this.clock.set("2027-12-29T18:00:00Z");
		for (int i = 0; i < 10; i++) {
			this.limiter.tryRequest();
		}
		this.limiter.refused();
		this.clock.set("2026-12-29T18:00:00Z");
		assertThat(this.limiter.tryRequest()).isTrue();
	}

	@Test
	void withoutConnectionThereIsNoAnswer() throws IOException {
		int port;
		try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			port = socket.getLocalPort();
		}
		OpenFoodFactsClient client = new OpenFoodFactsClient("http://127.0.0.1:" + port, "1", this.clock);
		try {
			assertThat(client.find("4000000000006")).isEqualTo(new OpenFoodFactsClient.Answer.Unavailable());
		}
		finally {
			client.close();
		}
	}

}
