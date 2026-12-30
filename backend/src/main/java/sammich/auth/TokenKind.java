package sammich.auth;

/** Kind of a credential. It decides what the credential may do, see {@link Permissions}. */
public enum TokenKind {

	CLAUDE, SHORTCUT, WIDGET,

	/** Created only by logging in, and accepted only as a cookie. */
	SESSION

}
