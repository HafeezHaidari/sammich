package sammich.targets;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import sammich.common.InvalidField;
import sammich.common.ValidationException;
import sammich.targets.SuggestionRules.ActivityLevel;
import sammich.targets.SuggestionRules.Goal;
import sammich.targets.SuggestionRules.Sex;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class SuggestionRulesTests {

	private static final int YEAR = 2026;

	private static SuggestionInput input(Sex sex, String height, String weight, int age, ActivityLevel activity,
			Goal goal, String rate) {
		return new SuggestionInput(new BigDecimal(height), new BigDecimal(weight), YEAR - age, sex, activity, goal,
				(rate != null) ? new BigDecimal(rate) : null);
	}

	/** Returns every error of the input or the result. */
	private static List<InvalidField> errors(SuggestionInput input) {
		ValidationException ex = catchThrowableOfType(ValidationException.class,
				() -> SuggestionRules.suggest(input, YEAR));
		return (ex != null) ? ex.getErrors() : List.of();
	}

	private static List<String> fields(SuggestionInput input) {
		return errors(input).stream().map((error) -> String.valueOf(error.field())).toList();
	}

	/** The table of the task. */
	@ParameterizedTest
	@CsvSource({
			"MALE,   180, 85,  1990, LIGHT,     LOSE,     0.5,  1800, 2880, 2330, 136, 271, 78",
			"FEMALE, 165, 62,  1994, SEDENTARY, MAINTAIN, ,     1330, 1862, 1860, 99,  227, 62",
			"FEMALE, 160, 55,  1980, SEDENTARY, LOSE,     0.38, 1159, 1623, 1200, 88,  122, 40",
			"MALE,   175, 130, 1976, SEDENTARY, LOSE,     1,    2149, 3008, 1910, 147, 187, 64",
			"MALE,   183, 72,  2001, MODERATE,  GAIN,     0.25, 1744, 3139, 3410, 115, 481, 114" })
	void calculatesReviewedExamples(Sex sex, BigDecimal height, BigDecimal weight, int birthYear,
			ActivityLevel activity, Goal goal, BigDecimal rate, BigDecimal resting, BigDecimal maintenance,
			BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat) {
		Suggestion suggestion = SuggestionRules
			.suggest(new SuggestionInput(height, weight, birthYear, sex, activity, goal, rate), YEAR);

		assertThat(suggestion.saved()).isFalse();
		assertThat(suggestion.calculation().restingKcal()).isEqualByComparingTo(resting);
		assertThat(suggestion.calculation().maintenanceKcal()).isEqualByComparingTo(maintenance);
		assertThat(suggestion.targets().kcal()).isEqualByComparingTo(kcal);
		assertThat(suggestion.targets().protein()).isEqualByComparingTo(protein);
		assertThat(suggestion.targets().carbs()).isEqualByComparingTo(carbs);
		assertThat(suggestion.targets().fat()).isEqualByComparingTo(fat);
	}

	@Test
	void rejectsTooLowResultWithHighestRate() {
		List<InvalidField> errors = errors(
				input(Sex.FEMALE, "160", "55", 46, ActivityLevel.SEDENTARY, Goal.LOSE, "0.5"));

		assertThat(errors).containsExactly(new InvalidField(null,
				"The result of 1070 kcal per day is below the limit of 1200 kcal for FEMALE. "
						+ "The highest weekly rate that stays within all limits is 0.38 kg."));
		assertThat(fields(input(Sex.FEMALE, "160", "55", 46, ActivityLevel.SEDENTARY, Goal.LOSE, "0.39")))
			.containsExactly("null");
	}

	@Test
	void saysThatLosingWeightCannotBeSuggested() {
		// Maintenance is 1202.6 kcal, so not even 0.01 kg per week is left: 1191.6 is rounded to 1190.
		assertThat(errors(input(Sex.FEMALE, "150", "47.25", 78, ActivityLevel.SEDENTARY, Goal.LOSE, "0.4")))
			.singleElement()
			.satisfies((error) -> assertThat(error.message()).contains("below the limit of 1200 kcal",
					"Losing weight cannot be suggested"));
	}

	/** Small and old people can need less than the limit even without losing weight. */
	@ParameterizedTest
	@CsvSource({ "MAINTAIN, ", "GAIN, 0.1" })
	void rejectsTooLowResultOfOtherGoals(Goal goal, String rate) {
		assertThat(errors(input(Sex.FEMALE, "140", "35", 90, ActivityLevel.SEDENTARY, goal, rate))).singleElement()
			.satisfies((error) -> assertThat(error.message()).contains("below the limit of 1200 kcal",
					"Targets cannot be suggested").doesNotContain("weekly rate"));
	}

	/** Maintenance is 1495.06 and 1494.92 kcal, which is rounded before it is compared. */
	@Test
	void limitForMenIs1500() {
		assertThat(SuggestionRules
			.suggest(input(Sex.MALE, "160", "56.29", 100, ActivityLevel.SEDENTARY, Goal.MAINTAIN, null), YEAR)
			.targets()
			.kcal()).isEqualByComparingTo("1500");
		assertThat(errors(input(Sex.MALE, "160", "56.28", 100, ActivityLevel.SEDENTARY, Goal.MAINTAIN, null)))
			.singleElement()
			.satisfies((error) -> assertThat(error.message()).contains("1490 kcal", "1500 kcal for MALE"));
	}

	// Limits of the input

	@ParameterizedTest
	@CsvSource({ "129.9, heightCm", "130, ", "230, ", "230.1, heightCm" })
	void limitsHeight(String height, String field) {
		assertLimit(input(Sex.MALE, height, "80", 30, ActivityLevel.HIGH, Goal.MAINTAIN, null), field);
	}

	@ParameterizedTest
	@CsvSource({ "29.9, weightKg", "30, ", "300, ", "300.1, weightKg" })
	void limitsWeight(String weight, String field) {
		assertLimit(input(Sex.MALE, "180", weight, 30, ActivityLevel.HIGH, Goal.MAINTAIN, null), field);
	}

	@ParameterizedTest
	@CsvSource({ "-1, birthYear", "18, birthYear", "19, ", "100, ", "101, birthYear", "-2147481623, birthYear" })
	void limitsAge(int age, String field) {
		assertLimit(input(Sex.MALE, "180", "80", age, ActivityLevel.HIGH, Goal.MAINTAIN, null), field);
	}

	@ParameterizedTest
	@CsvSource({
			// At most 1 kg
			"LOSE, 120, 1, ", "LOSE, 120, 1.01, weeklyRateKg", "LOSE, 100, 1, ",
			// At most 1% of the weight
			"LOSE, 80, 0.8, ", "LOSE, 80, 0.81, weeklyRateKg", "LOSE, 99.9, 1, weeklyRateKg",
			// At most 0.5% of the weight
			"GAIN, 80, 0.4, ", "GAIN, 80, 0.41, weeklyRateKg", "GAIN, 250, 1.25, ",
			// Greater than 0
			"LOSE, 80, 0.01, ", "LOSE, 80, 0, weeklyRateKg", "GAIN, 80, -0.1, weeklyRateKg", "LOSE, 80, -0.1, weeklyRateKg",
			"LOSE, 80, 1e1000000000, weeklyRateKg",
			// Missing or superfluous
			"LOSE, 80, , weeklyRateKg", "GAIN, 80, , weeklyRateKg", "MAINTAIN, 80, , ", "MAINTAIN, 80, 0.5, weeklyRateKg",
			"MAINTAIN, 80, 0, weeklyRateKg" })
	void limitsWeeklyRate(Goal goal, String weight, String rate, String field) {
		assertLimit(input(Sex.MALE, "180", weight, 30, ActivityLevel.HIGH, goal, rate), field);
	}

	@Test
	void namesLimitOfRateInKg() {
		assertThat(errors(input(Sex.MALE, "180", "85.5", 30, ActivityLevel.HIGH, Goal.LOSE, "0.9"))).singleElement()
			.satisfies((error) -> assertThat(error.message()).contains("1 kg", "1%", "here 0.85 kg"));
		assertThat(errors(input(Sex.MALE, "180", "85.5", 30, ActivityLevel.HIGH, Goal.GAIN, "0.9"))).singleElement()
			.satisfies((error) -> assertThat(error.message()).contains("0.5%", "here 0.42 kg"));
	}

	/** At 200 cm, a BMI of 18.5 is exactly 74 kg. Only losing weight is limited. */
	@ParameterizedTest
	@CsvSource({ "LOSE, 74, 0.1, ", "LOSE, 73.9, 0.1, goal", "LOSE, 73.99999, 0.1, goal", "MAINTAIN, 73.9, , ",
			"GAIN, 73.9, 0.1, " })
	void limitsLosingAtLowBmi(Goal goal, String weight, String rate, String field) {
		assertLimit(input(Sex.MALE, "200", weight, 30, ActivityLevel.HIGH, goal, rate), field);
	}

	@Test
	void requiresAllInputs() {
		assertThat(fields(new SuggestionInput(null, null, null, null, null, null, null))).containsExactly("heightCm",
				"weightKg", "birthYear", "sexForFormula", "activityLevel", "goal");
	}

	private static void assertLimit(SuggestionInput input, String rejectedField) {
		assertThat(fields(input)).isEqualTo((rejectedField != null) ? List.of(rejectedField) : List.of());
	}

	@ParameterizedTest
	@CsvSource({ "78, 0", "79, 1" })
	void warnsAboveAgeOfFormula(int age, int warnings) {
		Suggestion suggestion = SuggestionRules
			.suggest(input(Sex.MALE, "180", "80", age, ActivityLevel.LIGHT, Goal.MAINTAIN, null), YEAR);

		assertThat(suggestion.calculation().age()).isEqualTo(age);
		assertThat(suggestion.warnings()).hasSize(warnings)
			.allSatisfy((warning) -> assertThat(warning.code()).isEqualTo(TargetWarning.Code.AGE_ABOVE_FORMULA));
	}

	/** At 200 cm, a BMI of 18.5 is exactly 74 kg. The second one is shown as 18.5, but is lower. */
	@ParameterizedTest
	@CsvSource({ "MAINTAIN, 73.9, , UNDERWEIGHT", "MAINTAIN, 73.99999, , UNDERWEIGHT", "MAINTAIN, 74, , ",
			"MAINTAIN, 74.1, , ", "GAIN, 73.9, 0.1, ", "GAIN, 74, 0.1, ", "LOSE, 74, 0.1, " })
	void warnsAboutKeepingUnderweight(Goal goal, String weight, String rate, TargetWarning.Code warning) {
		Suggestion suggestion = SuggestionRules
			.suggest(input(Sex.MALE, "200", weight, 30, ActivityLevel.HIGH, goal, rate), YEAR);

		assertThat(suggestion.warnings()).extracting(TargetWarning::code)
			.isEqualTo((warning != null) ? List.of(warning) : List.of());
	}

	@Test
	void returnsAllWarnings() {
		assertThat(SuggestionRules
			.suggest(input(Sex.MALE, "200", "73", 79, ActivityLevel.HIGH, Goal.MAINTAIN, null), YEAR)
			.warnings()).extracting(TargetWarning::code)
			.containsExactly(TargetWarning.Code.AGE_ABOVE_FORMULA, TargetWarning.Code.UNDERWEIGHT);
	}

	/** At 200 cm, a BMI of 30 is 120 kg, which gives 192 g of protein. */
	@ParameterizedTest
	@CsvSource({ "119, 190", "120, 192", "121, 192", "300, 192" })
	void countsWeightForProteinUpToBmiOf30(String weight, String protein) {
		assertThat(SuggestionRules
			.suggest(input(Sex.MALE, "200", weight, 30, ActivityLevel.LIGHT, Goal.MAINTAIN, null), YEAR)
			.targets()
			.protein()).isEqualByComparingTo(protein);
	}

	@Test
	void describesAllActivityLevels() {
		assertThat(ActivityLevel.values()).allSatisfy((level) -> assertThat(SuggestionRules
			.suggest(input(Sex.MALE, "180", "80", 30, level, Goal.MAINTAIN, null), YEAR)
			.assumptions()).hasSize(7).anySatisfy((text) -> assertThat(text).contains(level.name(), level.description())));
	}

	/** Goes through all inputs in steps, always with the smallest, a middle and the highest allowed rate. */
	@Test
	void everySuggestionIsConsistentAndWithinLimits() {
		int suggestions = 0;
		int rejections = 0;
		for (int height = 130; height <= 230; height += 10) {
			for (int weight = 30; weight <= 300; weight += 9) {
				for (int age = 19; age <= 100; age += 9) {
					for (Sex sex : Sex.values()) {
						for (ActivityLevel activity : ActivityLevel.values()) {
							for (Goal goal : Goal.values()) {
								for (String rate : rates(goal, weight)) {
									if (check(input(sex, String.valueOf(height), String.valueOf(weight), age, activity, goal,
											rate))) {
										suggestions++;
									}
									else {
										rejections++;
									}
								}
							}
						}
					}
				}
			}
		}
		// Shows that the loop reaches both.
		assertThat(suggestions).isGreaterThan(100_000);
		assertThat(rejections).isGreaterThan(10_000);
	}

	private static List<String> rates(Goal goal, int weight) {
		BigDecimal highest = switch (goal) {
			case LOSE -> BigDecimal.ONE.min(BigDecimal.valueOf(weight).movePointLeft(2));
			case GAIN -> BigDecimal.valueOf(weight).multiply(new BigDecimal("0.005"));
			case MAINTAIN -> null;
		};
		return (highest != null)
				? List.of("0.01", highest.multiply(new BigDecimal("0.5")).toPlainString(), highest.toPlainString())
				: Collections.singletonList(null);
	}

	/** Returns whether there is a suggestion. If a rejection names a rate, that rate must work and a higher one not. */
	private static boolean check(SuggestionInput input) {
		Suggestion suggestion;
		try {
			suggestion = SuggestionRules.suggest(input, YEAR);
		}
		catch (ValidationException ex) {
			String message = ex.getErrors().getFirst().message();
			if (message.contains("highest weekly rate")) {
				BigDecimal rate = new BigDecimal(message.replaceAll(".* is ([0-9.]+) kg\\.", "$1"));
				assertThat(errors(withRate(input, rate))).isEmpty();
				assertThat(errors(withRate(input, rate.add(new BigDecimal("0.01"))))).isNotEmpty();
			}
			return false;
		}
		Suggestion.Values targets = suggestion.targets();
		BigDecimal energy = targets.protein()
			.add(targets.carbs())
			.multiply(new BigDecimal("4"))
			.add(targets.fat().multiply(new BigDecimal("9")));
		boolean valid = targets.carbs().signum() >= 0 && targets.protein().signum() > 0 && targets.fat().signum() > 0
				&& energy.subtract(targets.kcal()).abs().compareTo(new BigDecimal("5")) <= 0
				&& targets.kcal().compareTo(new BigDecimal((input.sexForFormula() == Sex.MALE) ? "1500" : "1200")) >= 0
				// It can be saved without a warning.
				&& TargetRules
					.warnings(new Targets(null, targets.kcal(), targets.protein(), targets.carbs(), targets.fat()))
					.isEmpty();
		assertThat(valid).as("%s %s", input.heightCm(), suggestion).isTrue();
		return true;
	}

	private static SuggestionInput withRate(SuggestionInput input, BigDecimal rate) {
		return new SuggestionInput(input.heightCm(), input.weightKg(), input.birthYear(), input.sexForFormula(),
				input.activityLevel(), input.goal(), rate);
	}

}
