package sammich.product;

/** Tells the client that saved or suggested values look wrong. */
public record LabelWarning(Code code, String message) {

	public enum Code {

		ENERGY_MISMATCH, POSSIBLE_KJ_VALUE,

		/** Only for a suggestion from a barcode lookup. */
		UNIT_UNCLEAR

	}

}
