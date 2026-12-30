package sammich.product;

/** Tells the client that saved values look wrong. */
public record LabelWarning(Code code, String message) {

	public enum Code {

		ENERGY_MISMATCH, POSSIBLE_KJ_VALUE

	}

}
