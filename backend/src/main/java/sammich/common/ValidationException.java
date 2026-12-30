package sammich.common;

import java.util.List;

/** Input breaks one or more rules. */
public class ValidationException extends RuntimeException {

	private final List<InvalidField> errors;

	public ValidationException(List<InvalidField> errors) {
		super("Validation failed");
		this.errors = List.copyOf(errors);
	}

	public List<InvalidField> getErrors() {
		return this.errors;
	}

}
