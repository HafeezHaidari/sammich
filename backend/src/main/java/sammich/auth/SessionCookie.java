package sammich.auth;

import java.time.Duration;

import org.springframework.http.ResponseCookie;

/** The cookie that holds the session of the dashboard. */
final class SessionCookie {

	/** Browsers accept the prefix only for secure cookies of exactly this host. */
	static final String NAME = "__Host-sammich_session";

	private SessionCookie() {
	}

	static String of(String token) {
		return cookie(token, AccessTokenService.SESSION_DURATION);
	}

	static String removal() {
		return cookie("", Duration.ZERO);
	}

	private static String cookie(String value, Duration maxAge) {
		return ResponseCookie.from(NAME, value)
			.httpOnly(true)
			.secure(true)
			.sameSite("Strict")
			.path("/")
			.maxAge(maxAge)
			.build()
			.toString();
	}

}
