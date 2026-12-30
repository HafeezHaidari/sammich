package sammich.common;

/** The addressed object does not exist. */
public class NotFoundException extends RuntimeException {

	/** @param message shown to the client, for example "Product not found." */
	public NotFoundException(String message) {
		super(message);
	}

}
