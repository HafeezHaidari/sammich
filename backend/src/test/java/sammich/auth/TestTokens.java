package sammich.auth;

import org.springframework.context.ApplicationContext;

import sammich.RestTests;

/** Creates credentials for tests in other packages. */
public final class TestTokens {

	private TestTokens() {
	}

	/** Creates a credential of this kind and returns its value. */
	public static String create(ApplicationContext context, TokenKind kind) {
		AccessTokenService tokens = context.getBean(AccessTokenService.class);
		return ((kind == TokenKind.SESSION) ? tokens.login(RestTests.ownerPassword()).orElseThrow()
				: tokens.create(new TokenInput(kind, "Example"))).token();
	}

}
