package sammich.auth;

class InvalidOwnerPasswordException extends RuntimeException {

	InvalidOwnerPasswordException() {
		super("The environment variable " + OwnerPassword.VARIABLE + " is missing, blank or shorter than "
				+ OwnerPassword.MIN_LENGTH + " characters.");
	}

}
