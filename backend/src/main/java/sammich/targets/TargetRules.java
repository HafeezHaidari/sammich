package sammich.targets;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import sammich.common.Dates;
import sammich.common.InvalidField;
import sammich.common.Numbers;

/** Rounds and checks targets, see "Targets and days" in docs/ARCHITECTURE.md. */
final class TargetRules {

	/** NICE NG246: less energy only within a specialist service. */
	static final BigDecimal MIN_KCAL = new BigDecimal("800");

	static final BigDecimal MAX_TARGET = new BigDecimal("100000");

	static final int MAX_DAYS_AHEAD = 365;

	private static final int SCALE = 1;

	/** NICE NG246 counts diets below this as low-energy diets. */
	private static final BigDecimal LOW_KCAL = new BigDecimal("1200");

	private static final BigDecimal KCAL_PER_G_FAT = new BigDecimal("9");

	private static final BigDecimal KCAL_PER_G_PROTEIN_OR_CARBS = new BigDecimal("4");

	private static final BigDecimal MIN_TOLERANCE = new BigDecimal("50");

	private static final BigDecimal RELATIVE_TOLERANCE = new BigDecimal("0.05");

	private TargetRules() {
	}

	/** Rounded input with its start date. It may only be stored if there are no errors. */
	record Result(Targets rounded, List<InvalidField> errors) {
	}

	static Result apply(TargetsInput input, LocalDate today) {
		List<InvalidField> errors = new ArrayList<>();
		LocalDate effectiveFrom = effectiveFrom(input.effectiveFrom(), today, errors);
		Targets rounded = new Targets(effectiveFrom, kcal(input.kcal(), errors),
				round("protein", input.protein(), errors), round("carbs", input.carbs(), errors),
				round("fat", input.fat(), errors));
		return new Result(rounded, List.copyOf(errors));
	}

	static List<TargetWarning> warnings(Targets targets) {
		List<TargetWarning> warnings = new ArrayList<>();
		if (isMismatch(targets)) {
			warnings.add(new TargetWarning(TargetWarning.Code.TARGETS_MISMATCH,
					"The kcal target does not fit the targets for protein, carbs and fat, "
							+ "so they cannot all be reached exactly. Check the values."));
		}
		if (targets.kcal() != null && targets.kcal().compareTo(LOW_KCAL) < 0) {
			warnings.add(new TargetWarning(TargetWarning.Code.LOW_ENERGY,
					"The kcal target is below " + LOW_KCAL.toPlainString()
							+ " kcal per day. So little energy should be planned with a doctor or dietitian."));
		}
		return List.copyOf(warnings);
	}

	private static boolean isMismatch(Targets targets) {
		if (targets.kcal() == null || targets.protein() == null || targets.carbs() == null || targets.fat() == null) {
			return false;
		}
		BigDecimal energy = targets.protein()
			.add(targets.carbs())
			.multiply(KCAL_PER_G_PROTEIN_OR_CARBS)
			.add(targets.fat().multiply(KCAL_PER_G_FAT));
		BigDecimal tolerance = MIN_TOLERANCE.max(targets.kcal().multiply(RELATIVE_TOLERANCE));
		return energy.subtract(targets.kcal()).abs().compareTo(tolerance) > 0;
	}

	/** Returns null if the date is invalid. */
	private static LocalDate effectiveFrom(String text, LocalDate today, List<InvalidField> errors) {
		if (text == null) {
			return today;
		}
		LocalDate date = Dates.parse("effectiveFrom", text, errors);
		if (date == null) {
			return null;
		}
		LocalDate last = today.plusDays(MAX_DAYS_AHEAD);
		if (date.isBefore(today) || date.isAfter(last)) {
			errors.add(new InvalidField("effectiveFrom", "must be between today, " + today + ", and " + MAX_DAYS_AHEAD
					+ " days ahead, " + last + ". Past days keep their targets"));
			return null;
		}
		return date;
	}

	private static BigDecimal kcal(BigDecimal value, List<InvalidField> errors) {
		BigDecimal rounded = round("kcal", value, errors);
		if (rounded != null && rounded.compareTo(MIN_KCAL) < 0) {
			errors.add(new InvalidField("kcal", "must be at least " + MIN_KCAL.toPlainString()
					+ ", because eating less is safe only under medical supervision"));
			return null;
		}
		return rounded;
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
			String minimum = field.equals("kcal") ? MIN_KCAL.toPlainString() : "0.1";
			errors.add(new InvalidField(field,
					"must be at least " + minimum + " and at most " + MAX_TARGET.toPlainString()));
			return null;
		}
		return rounded;
	}

}
