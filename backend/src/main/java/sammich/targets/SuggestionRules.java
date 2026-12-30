package sammich.targets;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import sammich.common.InvalidField;
import sammich.common.Numbers;
import sammich.common.ValidationException;

/**
 * Calculates suggested targets, see "Suggested targets" in docs/ARCHITECTURE.md, which also links the
 * sources. All limits, factors and constants of a suggestion are here.
 */
final class SuggestionRules {

	// Input. The ranges of height and weight are our own rule: they cover almost all adults and stop typing errors.

	static final BigDecimal MIN_HEIGHT_CM = new BigDecimal("130");

	static final BigDecimal MAX_HEIGHT_CM = new BigDecimal("230");

	static final BigDecimal MIN_WEIGHT_KG = new BigDecimal("30");

	static final BigDecimal MAX_WEIGHT_KG = new BigDecimal("300");

	/** Mifflin et al. 1990: the youngest person in the sample. Minors need individual advice. */
	static final int MIN_AGE = 19;

	/** Our own rule, against typing errors. */
	static final int MAX_AGE = 100;

	/** Mifflin et al. 1990: the oldest person in the sample. */
	private static final int MAX_AGE_OF_FORMULA = 78;

	// Weekly rate

	/** NHS and NICE: 0.5 to 1 kg per week. */
	private static final BigDecimal MAX_LOSS_KG = new BigDecimal("1");

	/** Our own rule, which protects light people: 1% of the weight per week. */
	private static final BigDecimal MAX_LOSS_SHARE = new BigDecimal("0.01");

	/** Iraki et al. 2019: 0.25 to 0.5% of the weight per week. */
	private static final BigDecimal MAX_GAIN_SHARE = new BigDecimal("0.005");

	/** WHO: a lower BMI is underweight. */
	private static final BigDecimal MIN_NORMAL_BMI = new BigDecimal("18.5");

	/** The rate is shown with this many decimals. */
	private static final int RATE_SCALE = 2;

	// Energy

	/** Mifflin et al. 1990: 10 kcal per kg, 6.25 per cm, minus 5 per year. {@link Sex} has the last summand. */
	private static final BigDecimal KCAL_PER_KG = new BigDecimal("10");

	private static final BigDecimal KCAL_PER_CM = new BigDecimal("6.25");

	private static final BigDecimal KCAL_PER_YEAR = new BigDecimal("5");

	/** 7700 kcal per kg of body weight, divided by 7 days. A rule of thumb, see Hall 2008. */
	private static final BigDecimal DAILY_KCAL_PER_WEEKLY_KG = new BigDecimal("1100");

	/** The energy is rounded to 10 kcal. Our own rule, because the formula is not more precise than that. */
	private static final int KCAL_SCALE = -1;

	/** Half of the rounding step: a value this far below a limit is still rounded up to it. */
	private static final BigDecimal KCAL_ROUNDED_UP = new BigDecimal("5");

	// Macronutrients

	/** ISSN 2017: 1.4 to 2.0 g per kg for people who exercise. */
	private static final BigDecimal PROTEIN_PER_KG = new BigDecimal("1.6");

	/** Our own rule: weight above this BMI does not count for protein, or the result would be too high. */
	private static final BigDecimal MAX_BMI_FOR_PROTEIN = new BigDecimal("30");

	/** EFSA 2010: 20 to 35% of the energy. */
	private static final BigDecimal FAT_SHARE = new BigDecimal("0.3");

	/** Regulation (EU) 1169/2011, Annex XIV. */
	private static final BigDecimal KCAL_PER_G_FAT = new BigDecimal("9");

	/** Regulation (EU) 1169/2011, Annex XIV. */
	private static final BigDecimal KCAL_PER_G_PROTEIN_OR_CARBS = new BigDecimal("4");

	/** BMI = weight in kg × 10,000 ÷ (height in cm)². */
	private static final BigDecimal SQUARE_CM_PER_SQUARE_M = new BigDecimal("10000");

	private SuggestionRules() {
	}

	/** The formula knows only these two. */
	enum Sex {

		/** Mifflin et al. 1990: minus 161. NHLBI and ACC/AHA: 1200 to 1500 kcal for women who lose weight. */
		FEMALE("-161", "1200"),

		/** Mifflin et al. 1990: plus 5. NHLBI and ACC/AHA: 1500 to 1800 kcal for men who lose weight. */
		MALE("5", "1500");

		private final BigDecimal summand;

		private final BigDecimal minKcal;

		Sex(String summand, String minKcal) {
			this.summand = new BigDecimal(summand);
			this.minKcal = new BigDecimal(minKcal);
		}

	}

	/** DGE/ÖGE 2024: the lower end of each range. MODERATE also covers the extra 0.3 for sport. */
	enum ActivityLevel {

		SEDENTARY("1.4", "only sitting work, little or no exhausting leisure activity"),

		LIGHT("1.6",
				"sitting work with some walking and standing, little or no exhausting leisure activity"),

		MODERATE("1.8", "mostly walking or standing work, or SEDENTARY or LIGHT with 30 to 60 minutes of sport "
				+ "4 to 5 times a week"),

		HIGH("2.0", "physically exhausting work, or very active leisure time");

		private final BigDecimal factor;

		private final String description;

		ActivityLevel(String factor, String description) {
			this.factor = new BigDecimal(factor);
			this.description = description;
		}

		String description() {
			return this.description;
		}

	}

	enum Goal {

		LOSE, MAINTAIN, GAIN

	}

	static List<InvalidField> validate(SuggestionInput input, int currentYear) {
		List<InvalidField> errors = new ArrayList<>();
		boolean heightValid = checkRange("heightCm", input.heightCm(), MIN_HEIGHT_CM, MAX_HEIGHT_CM, errors);
		boolean weightValid = checkRange("weightKg", input.weightKg(), MIN_WEIGHT_KG, MAX_WEIGHT_KG, errors);
		checkBirthYear(input.birthYear(), currentYear, errors);
		checkRequired("sexForFormula", input.sexForFormula(), errors);
		checkRequired("activityLevel", input.activityLevel(), errors);
		checkRequired("goal", input.goal(), errors);
		if (input.goal() == Goal.LOSE && heightValid && weightValid
				&& isUnderweight(input)) {
			errors.add(new InvalidField("goal", "must not be LOSE with a BMI below " + MIN_NORMAL_BMI
					+ ", which is underweight"));
		}
		checkRate(input, weightValid, errors);
		return List.copyOf(errors);
	}

	static Suggestion suggest(SuggestionInput input, int currentYear) {
		List<InvalidField> errors = validate(input, currentYear);
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
		int age = currentYear - input.birthYear();
		BigDecimal resting = KCAL_PER_KG.multiply(input.weightKg())
			.add(KCAL_PER_CM.multiply(input.heightCm()))
			.subtract(KCAL_PER_YEAR.multiply(BigDecimal.valueOf(age)))
			.add(input.sexForFormula().summand);
		BigDecimal maintenance = resting.multiply(input.activityLevel().factor);
		BigDecimal adjustment = adjustment(input);
		BigDecimal kcal = maintenance.add(adjustment).setScale(KCAL_SCALE, RoundingMode.HALF_UP);
		checkResult(input, maintenance, kcal);

		BigDecimal protein = input.weightKg()
			.min(weightAtBmi(MAX_BMI_FOR_PROTEIN, input.heightCm()))
			.multiply(PROTEIN_PER_KG)
			.setScale(0, RoundingMode.HALF_UP);
		BigDecimal fat = kcal.multiply(FAT_SHARE).divide(KCAL_PER_G_FAT, 0, RoundingMode.HALF_UP);
		BigDecimal carbs = kcal.subtract(protein.multiply(KCAL_PER_G_PROTEIN_OR_CARBS))
			.subtract(fat.multiply(KCAL_PER_G_FAT))
			.divide(KCAL_PER_G_PROTEIN_OR_CARBS, 0, RoundingMode.HALF_UP);
		BigDecimal bmi = input.weightKg()
			.multiply(SQUARE_CM_PER_SQUARE_M)
			.divide(input.heightCm().multiply(input.heightCm()), 1, RoundingMode.HALF_UP);

		return new Suggestion(false, new Suggestion.Values(kcal, protein, carbs, fat),
				new Suggestion.Calculation("Mifflin-St Jeor", age, bmi, whole(resting), input.activityLevel().factor,
						whole(maintenance), whole(adjustment)),
				assumptions(age, input.activityLevel()), warnings(input, age));
	}

	/** Difference to the maintenance energy per day. The rate is null only for MAINTAIN. */
	private static BigDecimal adjustment(SuggestionInput input) {
		return switch (input.goal()) {
			case LOSE -> input.weeklyRateKg().multiply(DAILY_KCAL_PER_WEEKLY_KG).negate();
			case MAINTAIN -> BigDecimal.ZERO;
			case GAIN -> input.weeklyRateKg().multiply(DAILY_KCAL_PER_WEEKLY_KG);
		};
	}

	/** The limits also hold for the other goals, because small and old people can need less than that. */
	private static void checkResult(SuggestionInput input, BigDecimal maintenance, BigDecimal kcal) {
		BigDecimal minimum = input.sexForFormula().minKcal;
		if (kcal.compareTo(minimum) >= 0) {
			return;
		}
		String message = "The result of " + kcal.toPlainString() + " kcal per day is below the limit of "
				+ minimum.toPlainString() + " kcal for " + input.sexForFormula() + ". ";
		if (input.goal() != Goal.LOSE) {
			message += "Targets cannot be suggested for these values. A doctor or dietitian can give individual advice.";
		}
		else {
			// The requested rate is within the other limits and higher than this one, so this one is too.
			BigDecimal highestRate = maintenance.subtract(minimum.subtract(KCAL_ROUNDED_UP))
				.divide(DAILY_KCAL_PER_WEEKLY_KG, RATE_SCALE, RoundingMode.DOWN);
			message += (highestRate.signum() > 0)
					? "The highest weekly rate that stays within all limits is " + highestRate + " kg."
					: "Losing weight cannot be suggested for these values. "
							+ "A doctor or dietitian can give individual advice.";
		}
		throw new ValidationException(List.of(new InvalidField(null, message)));
	}

	private static List<String> assumptions(int age, ActivityLevel activity) {
		return List.of(
				// Frankenfield 2013 (doi 10.1016/j.clnu.2013.03.022): 82% within 10%, obese people 75%.
				"Resting energy is estimated with the Mifflin-St Jeor formula. For about 8 in 10 adults it is within 10% "
						+ "of the measured value, for people with obesity less often.",
				"The age of " + age + " comes from the year of birth alone. It can be one year too high, which changes "
						+ "the result by about 10 kcal.",
				"The activity factor is " + activity.factor.toPlainString() + " for " + activity + ": "
						+ activity.description + ".",
				"1 kg of body weight counts as 7700 kcal. This is a rule of thumb, and real changes slow down over time.",
				"Protein is " + PROTEIN_PER_KG + " g per kg of body weight. Weight above a BMI of " + MAX_BMI_FOR_PROTEIN
						+ " does not count.",
				"Fat provides 30% of the energy. Carbohydrate provides what protein and fat leave.",
				"The result is an estimate and not medical advice. It does not apply during pregnancy, while "
						+ "breastfeeding, or with an illness or eating disorder.");
	}

	private static List<TargetWarning> warnings(SuggestionInput input, int age) {
		List<TargetWarning> warnings = new ArrayList<>();
		if (age > MAX_AGE_OF_FORMULA) {
			warnings.add(new TargetWarning(TargetWarning.Code.AGE_ABOVE_FORMULA,
					"The formula was developed with people from " + MIN_AGE + " to " + MAX_AGE_OF_FORMULA
							+ " years, so the result is less certain at this age."));
		}
		// LOSE is rejected, and GAIN is the right direction.
		if (input.goal() == Goal.MAINTAIN && isUnderweight(input)) {
			warnings.add(new TargetWarning(TargetWarning.Code.UNDERWEIGHT, "The BMI is below " + MIN_NORMAL_BMI
					+ ", which is underweight. These targets would keep that weight. "
					+ "A doctor or dietitian can give individual advice."));
		}
		return List.copyOf(warnings);
	}

	/** Compares exactly, not the rounded BMI of the result. Needs a valid height and weight. */
	private static boolean isUnderweight(SuggestionInput input) {
		return input.weightKg().compareTo(weightAtBmi(MIN_NORMAL_BMI, input.heightCm())) < 0;
	}

	private static boolean checkRange(String field, BigDecimal value, BigDecimal minimum, BigDecimal maximum,
			List<InvalidField> errors) {
		if (!checkRequired(field, value, errors)) {
			return false;
		}
		if (!Numbers.hasAllowedDigits(value)) {
			errors.add(new InvalidField(field, Numbers.TOO_MANY_DIGITS));
			return false;
		}
		if (value.compareTo(minimum) < 0 || value.compareTo(maximum) > 0) {
			errors.add(new InvalidField(field, "must be between " + minimum + " and " + maximum));
			return false;
		}
		return true;
	}

	private static boolean checkRequired(String field, Object value, List<InvalidField> errors) {
		if (value == null) {
			errors.add(new InvalidField(field, "is required"));
		}
		return value != null;
	}

	private static void checkBirthYear(Integer birthYear, int currentYear, List<InvalidField> errors) {
		if (!checkRequired("birthYear", birthYear, errors)) {
			return;
		}
		// A long, because the difference to an extreme year would overflow.
		long age = (long) currentYear - birthYear;
		if (age < MIN_AGE) {
			errors.add(new InvalidField("birthYear", "must give an age of at least " + MIN_AGE
					+ ". The formula was developed with people from " + MIN_AGE + " to " + MAX_AGE_OF_FORMULA
					+ " years, and minors need individual advice"));
		}
		else if (age > MAX_AGE) {
			errors.add(new InvalidField("birthYear", "must give an age of at most " + MAX_AGE));
		}
	}

	private static void checkRate(SuggestionInput input, boolean weightValid, List<InvalidField> errors) {
		BigDecimal rate = input.weeklyRateKg();
		if (rate == null) {
			if (input.goal() == Goal.LOSE || input.goal() == Goal.GAIN) {
				errors.add(new InvalidField("weeklyRateKg", "is required for " + input.goal()));
			}
			return;
		}
		if (input.goal() == Goal.MAINTAIN) {
			errors.add(new InvalidField("weeklyRateKg", "is not allowed for MAINTAIN"));
			return;
		}
		if (!Numbers.hasAllowedDigits(rate)) {
			errors.add(new InvalidField("weeklyRateKg", Numbers.TOO_MANY_DIGITS));
			return;
		}
		if (rate.signum() <= 0) {
			errors.add(new InvalidField("weeklyRateKg", "must be greater than 0"));
			return;
		}
		if (input.goal() == Goal.LOSE && (rate.compareTo(MAX_LOSS_KG) > 0
				|| weightValid && rate.compareTo(input.weightKg().multiply(MAX_LOSS_SHARE)) > 0)) {
			errors.add(new InvalidField("weeklyRateKg",
					"must be at most 1 kg and at most 1% of the body weight for LOSE" + highest(input, weightValid)));
		}
		if (input.goal() == Goal.GAIN && weightValid
				&& rate.compareTo(input.weightKg().multiply(MAX_GAIN_SHARE)) > 0) {
			errors.add(new InvalidField("weeklyRateKg",
					"must be at most 0.5% of the body weight for GAIN" + highest(input, weightValid)));
		}
	}

	/** Names the limit in kg, so that the client does not have to calculate it. */
	private static String highest(SuggestionInput input, boolean weightValid) {
		if (!weightValid) {
			return "";
		}
		BigDecimal limit = (input.goal() == Goal.LOSE)
				? MAX_LOSS_KG.min(input.weightKg().multiply(MAX_LOSS_SHARE))
				: input.weightKg().multiply(MAX_GAIN_SHARE);
		return ", here " + limit.setScale(RATE_SCALE, RoundingMode.DOWN) + " kg";
	}

	/** Exact, so that limits of the BMI can be checked without a division. */
	private static BigDecimal weightAtBmi(BigDecimal bmi, BigDecimal heightCm) {
		return bmi.multiply(heightCm).multiply(heightCm).divide(SQUARE_CM_PER_SQUARE_M);
	}

	private static BigDecimal whole(BigDecimal value) {
		return value.setScale(0, RoundingMode.HALF_UP);
	}

}
