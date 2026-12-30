package sammich.product;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import sammich.common.InvalidField;
import sammich.common.Numbers;
import sammich.common.Texts;

/** Checks and converts label values, see "Label input" in docs/ARCHITECTURE.md. */
final class LabelRules {

	private static final int MAX_TEXT_LENGTH = 200;

	private static final int SCALE = 2;

	private static final BigDecimal HUNDRED = new BigDecimal("100");

	private static final BigDecimal MAX_VALUES_PER = new BigDecimal("10000");

	/** Largest values the database columns can hold. */
	private static final BigDecimal MAX_NUTRIENT = new BigDecimal("99999.99");

	private static final BigDecimal MAX_SERVING_SIZE = new BigDecimal("999999.99");

	private static final BigDecimal KCAL_PER_G_FAT = new BigDecimal("9");

	private static final BigDecimal KCAL_PER_G_PROTEIN_OR_CARBS = new BigDecimal("4");

	private static final BigDecimal KCAL_PER_G_FIBRE = new BigDecimal("2");

	private static final BigDecimal MAX_KCAL_PER_G_POLYOLS = new BigDecimal("2.4");

	private static final BigDecimal MIN_TOLERANCE = new BigDecimal("20");

	private static final BigDecimal RELATIVE_TOLERANCE = new BigDecimal("0.15");

	private static final BigDecimal MIN_KJ_RATIO = new BigDecimal("3.6");

	private static final BigDecimal MAX_KJ_RATIO = new BigDecimal("4.8");

	private LabelRules() {
	}

	/** Converted input. The values may only be stored if there are no errors. */
	record Result(String name, String brand, Basis basis, Nutrients per100, BigDecimal servingSize,
			List<InvalidField> errors) {
	}

	static Result apply(ProductInput input) {
		List<InvalidField> errors = new ArrayList<>();
		String name = Texts.trim(input.name());
		if (name == null || name.isEmpty()) {
			errors.add(new InvalidField("name", "is required"));
		}
		else {
			checkText("name", name, errors);
		}
		String brand = Texts.trim(input.brand());
		if (brand != null && brand.isEmpty()) {
			brand = null;
		}
		if (brand != null) {
			checkText("brand", brand, errors);
		}
		if (input.basis() == null) {
			errors.add(new InvalidField("basis", "is required"));
		}

		BigDecimal valuesPer = valuesPer(input.valuesPer(), errors);
		Nutrients per100 = new Nutrients(required("kcal", input.kcal(), valuesPer, errors),
				required("protein", input.protein(), valuesPer, errors),
				required("carbs", input.carbs(), valuesPer, errors), required("fat", input.fat(), valuesPer, errors),
				nutrient("fibre", input.fibre(), valuesPer, errors),
				nutrient("polyols", input.polyols(), valuesPer, errors));
		// Without a valid reference amount the limits per 100 mean nothing.
		if (valuesPer != null) {
			checkLimits(input.basis(), per100, errors);
		}
		return new Result(name, brand, input.basis(), per100, servingSize(input.servingSize(), errors),
				List.copyOf(errors));
	}

	static List<LabelWarning> warnings(Nutrients per100) {
		BigDecimal kcal = per100.kcal();
		BigDecimal fibre = zeroIfNull(per100.fibre());
		BigDecimal polyols = zeroIfNull(per100.polyols());
		BigDecimal low = per100.protein()
			.add(per100.carbs())
			.subtract(polyols)
			.multiply(KCAL_PER_G_PROTEIN_OR_CARBS)
			.add(per100.fat().multiply(KCAL_PER_G_FAT));
		BigDecimal high = low.add(fibre.multiply(KCAL_PER_G_FIBRE)).add(polyols.multiply(MAX_KCAL_PER_G_POLYOLS));
		BigDecimal tolerance = MIN_TOLERANCE.max(kcal.multiply(RELATIVE_TOLERANCE));

		boolean plausible = kcal.compareTo(low.subtract(tolerance)) >= 0 && kcal.compareTo(high.add(tolerance)) <= 0;
		if (plausible) {
			return List.of();
		}
		// Comparing with multiples of high avoids a division.
		if (high.signum() > 0 && kcal.compareTo(high.multiply(MIN_KJ_RATIO)) >= 0
				&& kcal.compareTo(high.multiply(MAX_KJ_RATIO)) <= 0) {
			return List.of(new LabelWarning(LabelWarning.Code.POSSIBLE_KJ_VALUE,
					"The energy value looks like kJ. Check that the kcal value of the label was used."));
		}
		return List.of(new LabelWarning(LabelWarning.Code.ENERGY_MISMATCH,
				"The kcal value does not fit protein, carbs and fat. Check the values. "
						+ "This is normal for alcoholic drinks."));
	}

	private static void checkText(String field, String text, List<InvalidField> errors) {
		if (Texts.length(text) > MAX_TEXT_LENGTH) {
			errors.add(new InvalidField(field, "must have at most " + MAX_TEXT_LENGTH + " characters"));
		}
		if (!Texts.isStorable(text)) {
			errors.add(new InvalidField(field, "contains invalid characters"));
		}
	}

	/** Returns null if the value is invalid. */
	private static BigDecimal valuesPer(BigDecimal value, List<InvalidField> errors) {
		if (value == null) {
			return HUNDRED;
		}
		if (!Numbers.hasAllowedDigits(value)) {
			errors.add(new InvalidField("valuesPer", Numbers.TOO_MANY_DIGITS));
			return null;
		}
		if (value.signum() <= 0 || value.compareTo(MAX_VALUES_PER) > 0) {
			errors.add(new InvalidField("valuesPer",
					"must be greater than 0 and at most " + MAX_VALUES_PER.toPlainString()));
			return null;
		}
		return value;
	}

	private static BigDecimal required(String field, BigDecimal value, BigDecimal valuesPer,
			List<InvalidField> errors) {
		if (value == null) {
			errors.add(new InvalidField(field, "is required"));
			return null;
		}
		return nutrient(field, value, valuesPer, errors);
	}

	/** Converts to per 100. Returns null if the value is missing or invalid. */
	private static BigDecimal nutrient(String field, BigDecimal value, BigDecimal valuesPer,
			List<InvalidField> errors) {
		if (value == null) {
			return null;
		}
		if (!Numbers.hasAllowedDigits(value)) {
			errors.add(new InvalidField(field, Numbers.TOO_MANY_DIGITS));
			return null;
		}
		BigDecimal per100 = (valuesPer != null)
				? value.multiply(HUNDRED).divide(valuesPer, SCALE, RoundingMode.HALF_UP)
				: value.setScale(SCALE, RoundingMode.HALF_UP);
		if (per100.signum() < 0) {
			errors.add(new InvalidField(field, "must not be negative"));
			return null;
		}
		if (valuesPer != null && per100.compareTo(MAX_NUTRIENT) > 0) {
			errors.add(new InvalidField(field, "must be at most " + MAX_NUTRIENT + " per 100"));
			return null;
		}
		return per100;
	}

	private static BigDecimal servingSize(BigDecimal value, List<InvalidField> errors) {
		if (value == null) {
			return null;
		}
		if (!Numbers.hasAllowedDigits(value)) {
			errors.add(new InvalidField("servingSize", Numbers.TOO_MANY_DIGITS));
			return null;
		}
		BigDecimal rounded = value.setScale(SCALE, RoundingMode.HALF_UP);
		if (rounded.signum() <= 0 || rounded.compareTo(MAX_SERVING_SIZE) > 0) {
			errors.add(new InvalidField("servingSize", "must be at least 0.01 and at most " + MAX_SERVING_SIZE));
			return null;
		}
		return rounded;
	}

	private static void checkLimits(Basis basis, Nutrients per100, List<InvalidField> errors) {
		if (per100.polyols() != null && per100.carbs() != null && per100.polyols().compareTo(per100.carbs()) > 0) {
			errors.add(new InvalidField(null, "polyols must not be greater than carbs"));
		}
		if (basis == null) {
			return;
		}
		BigDecimal maxKcal = new BigDecimal((basis == Basis.G) ? "950" : "1100");
		BigDecimal maxSum = new BigDecimal((basis == Basis.G) ? "105" : "150");
		String unit = (basis == Basis.G) ? "g" : "ml";
		if (per100.kcal() != null && per100.kcal().compareTo(maxKcal) > 0) {
			errors.add(new InvalidField("kcal", "must be at most " + maxKcal + " per 100 " + unit));
		}
		if (Stream.of(per100.protein(), per100.carbs(), per100.fat()).allMatch((value) -> value != null)
				&& per100.protein().add(per100.carbs()).add(per100.fat()).compareTo(maxSum) > 0) {
			errors.add(new InvalidField(null,
					"protein, carbs and fat together must be at most " + maxSum + " g per 100 " + unit));
		}
	}

	private static BigDecimal zeroIfNull(BigDecimal value) {
		return (value != null) ? value : BigDecimal.ZERO;
	}

}
