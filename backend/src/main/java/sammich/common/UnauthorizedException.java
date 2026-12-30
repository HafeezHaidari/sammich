package sammich.common;

import java.util.Map;

/** There is no valid credential. The response tells how to get one. */
public class UnauthorizedException extends ApiException {

	private final String challenge;

	/** @param challenge value of the header WWW-Authenticate */
	public UnauthorizedException(String message, String challenge) {
		super(ErrorCode.UNAUTHORIZED, message, Map.of());
		this.challenge = challenge;
	}

	public String getChallenge() {
		return this.challenge;
	}

}
