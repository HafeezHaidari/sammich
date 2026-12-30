package sammich.targets;

/** Tells the user that targets were accepted or suggested, but need attention. */
public record TargetWarning(Code code, String message) {

	public enum Code {

		TARGETS_MISMATCH, LOW_ENERGY, AGE_ABOVE_FORMULA, UNDERWEIGHT

	}

}
