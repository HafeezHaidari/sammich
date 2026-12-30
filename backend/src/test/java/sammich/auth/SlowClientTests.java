package sammich.auth;

import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Clients that never finish their request must not block others. */
class SlowClientTests extends AuthTests {

	/** More than the 200 platform threads that Tomcat has by default, but fewer than max-connections. */
	private static final int CONNECTIONS = 250;

	@Test
	void unfinishedBodiesDoNotBlockOthers() throws Exception {
		String token = credential(TokenKind.WIDGET);
		List<Socket> sockets = new ArrayList<>();
		try {
			for (int i = 0; i < CONNECTIONS; i++) {
				Socket socket = new Socket("localhost", this.port);
				sockets.add(socket);
				// The server waits for the rest of the body.
				socket.getOutputStream()
					.write(("POST " + LOGIN + " HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/json\r\n"
							+ "Content-Length: 1000\r\n\r\n{").getBytes(StandardCharsets.ISO_8859_1));
			}
			assertThat(send(bearer(TODAY, token).timeout(Duration.ofSeconds(5)).GET()).statusCode()).isEqualTo(200);
		}
		finally {
			for (Socket socket : sockets) {
				socket.close();
			}
		}
	}

}
