package sammich.targets;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import sammich.common.InvalidField;
import sammich.common.Numbers;

/** Rounds and checks targets, see "Targets and days" in docs/ARCHITECTURE.md. */
final class TargetRules {

	private static final int SCALE = 1;

	private static final BigDecimal MAX_TARGET = new BigDecimal("100000");

	private TargetRules() {
	}

	/** Rounded input. The values may only be stored if there are no errors. */
	record Result(TargetsInput rounded, List<InvalidField> errors) {
	}

	static Result apply(TargetsInput input) {
		List<InvalidField> errors = new ArrayList<>();
		TargetsInput rounded = new TargetsInput(round("kcal", input.kcal(), errors),
				round("protein", input.protein(), errors), round("carbs", input.carbs(), errors),
				round("fat", input.fat(), errors));
		return new Result(rounded, List.copyOf(errors));
	}

	/** Returns null if the value is missing or invalid. */
	private static BigDecimal round(String field, BigDecimal value, List<InvalidField> errors) {
		if (value == null) {
			return null;
		}
		if (!Numbers.hasAllowedDigits(value)) {
			errors.add(new InvalidField(field, Numbers.TOO_MANY_DIGITS));
			return null;
		}
		BigDecimal rounded = value.setScale(SCALE, RoundingMode.HALF_UP);
		if (rounded.signum() <= 0 || rounded.compareTo(MAX_TARGET) > 0) {
			errors.add(new InvalidField(field, "must be at least 0.1 and at most " + MAX_TARGET.toPlainString()));
			return null;
		}
		return rounded;
	}

}
