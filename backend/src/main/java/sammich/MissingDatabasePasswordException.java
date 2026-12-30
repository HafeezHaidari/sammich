package sammich;

class MissingDatabasePasswordException extends RuntimeException {

	MissingDatabasePasswordException() {
		super("The environment variable " + DatabasePasswordCheck.VARIABLE + " is missing or blank.");
	}

}
