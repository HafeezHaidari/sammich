package sammich.product;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import sammich.common.InvalidField;

import static org.assertj.core.api.Assertions.assertThat;

class LabelRulesTests {

	private static final String TOO_MANY_DIGITS = "must have at most 10 digits before and 20 after the decimal point";

	// Limits, on both sides of the boundary

	@ParameterizedTest
	@CsvSource({ "G, 950, true", "G, 950.004, true", "G, 950.005, false", "G, 950.01, false", "ML, 1100, true",
			"ML, 1100.004, true", "ML, 1100.005, false", "ML, 1100.01, false" })
	void limitsKcal(Basis basis, String kcal, boolean valid) {
		List<InvalidField> errors = errors(input().basis(basis).set("kcal", kcal));

		if (valid) {
			assertThat(errors).isEmpty();
		}
		else {
			assertThat(errors).extracting(InvalidField::field).containsExactly("kcal");
		}
	}

	@ParameterizedTest
	@CsvSource({ "G, 35, 35, 35, true", "G, 35, 35, 35.01, false", "G, 105, 0, 0, true", "G, 0, 105.01, 0, false",
			"ML, 50, 50, 50, true", "ML, 50, 50, 50.01, false", "ML, 0, 0, 150, true", "ML, 150.01, 0, 0, false" })
	void limitsSumOfMacros(Basis basis, String protein, String carbs, String fat, boolean valid) {
		List<InvalidField> errors = errors(
				input().basis(basis).set("protein", protein).set("carbs", carbs).set("fat", fat));

		if (valid) {
			assertThat(errors).isEmpty();
		}
		else {
			assertThat(errors).singleElement().satisfies((error) -> {
				assertThat(error.field()).isNull();
				assertThat(error.message()).startsWith("protein, carbs and fat together");
			});
		}
	}

	@ParameterizedTest
	@EnumSource(Basis.class)
	void limitsPolyolsToCarbs(Basis basis) {
		assertThat(errors(input().basis(basis).set("carbs", "4").set("polyols", "4"))).isEmpty();
		assertThat(errors(input().basis(basis).set("carbs", "4").set("polyols", "4.01")))
			.containsExactly(new InvalidField(null, "polyols must not be greater than carbs"));
	}

	@ParameterizedTest
	@CsvSource({ "G, kcal", "G, protein", "G, carbs", "G, fat", "G, fibre", "G, polyols", "ML, kcal", "ML, protein",
			"ML, carbs", "ML, fat", "ML, fibre", "ML, polyols" })
	void rejectsNegativeValuesAfterRounding(Basis basis, String field) {
		assertThat(errors(input().basis(basis).set(field, "0"))).isEmpty();
		assertThat(errors(input().basis(basis).set(field, "-0.004"))).isEmpty();
		assertThat(errors(input().basis(basis).set(field, "-0.005")))
			.containsExactly(new InvalidField(field, "must not be negative"));
	}

	@Test
	void limitsFibreToTheColumn() {
		assertThat(errors(input().set("fibre", "99999.99"))).isEmpty();
		assertThat(errors(input().set("fibre", "100000"))).extracting(InvalidField::field).containsExactly("fibre");
	}

	@ParameterizedTest
	@CsvSource({ "0.0000000001, true", "10000, true", "0, false", "-1, false", "10000.0000000001, false" })
	void limitsValuesPer(String valuesPer, boolean valid) {
		Input input = input().set("kcal", "0").set("protein", "0").set("carbs", "0").set("fat", "0");

		assertThat(errors(input.set("valuesPer", valuesPer)).isEmpty()).isEqualTo(valid);
	}

	@ParameterizedTest
	@CsvSource({ "0.005, true", "0.004, false", "0, false", "-1, false", "999999.99, true", "999999.995, false" })
	void limitsServingSize(String servingSize, boolean valid) {
		assertThat(errors(input().set("servingSize", servingSize)).isEmpty()).isEqualTo(valid);
	}

	@ParameterizedTest
	@ValueSource(strings = { "kcal", "protein", "carbs", "fat", "fibre", "polyols", "valuesPer", "servingSize" })
	void limitsDigits(String field) {
		for (String value : List.of("1e1000000000", "-1e1000000000", "1e-1000000000", "0e2147483647", "10000000000",
				"0.000000000000000000001")) {
			assertThat(errors(input().set(field, value))).as(value)
				.containsExactly(new InvalidField(field, TOO_MANY_DIGITS));
		}
		assertThat(errors(input().set(field, "9999999999.9999999999"))).extracting(InvalidField::message)
			.doesNotContain(TOO_MANY_DIGITS);
	}

	@Test
	void limitsLengthOfNameAndBrand() {
		// An emoji is two chars in Java, but one character in PostgreSQL.
		assertThat(errors(input().name("🥪".repeat(200)).brand("b".repeat(200)))).isEmpty();
		assertThat(errors(input().name("n".repeat(201)).brand("b".repeat(201)))).extracting(InvalidField::field)
			.containsExactly("name", "brand");
	}

	// Text

	@Test
	void trimsNameAndBrand() {
		LabelRules.Result result = LabelRules.apply(input().name(" \u00a0Skyr\t").brand(" Example Dairy\n").build());

		assertThat(result.name()).isEqualTo("Skyr");
		assertThat(result.brand()).isEqualTo("Example Dairy");
		assertThat(LabelRules.apply(input().brand(" \u00a0 ").build()).brand()).isNull();
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "  ", "\u00a0", "\u0085", "\u2028" })
	void rejectsBlankName(String name) {
		assertThat(errors(input().name(name))).containsExactly(new InvalidField("name", "is required"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "a\u0000b", "a\ud83eb" })
	void rejectsTextThatPostgresCannotStore(String text) {
		assertThat(errors(input().name(text).brand(text))).containsExactly(
				new InvalidField("name", "contains invalid characters"),
				new InvalidField("brand", "contains invalid characters"));
	}

	@Test
	void reportsAllErrorsTogether() {
		ProductInput input = new ProductInput(null, null, null, null, null, null, null, new BigDecimal("-1"), null,
				new BigDecimal("0"), new BigDecimal("0"));

		assertThat(LabelRules.apply(input).errors()).extracting(InvalidField::field)
			.containsExactly("name", "basis", "valuesPer", "kcal", "protein", "carbs", "fat", "fibre", "servingSize");
	}

	// Conversion

	@Test
	void convertsPerServingLabelToPer100() {
		Input input = input().set("valuesPer", "30")
			.set("kcal", "114")
			.set("protein", "1")
			.set("carbs", "20")
			.set("fat", "0.5")
			.set("servingSize", "30");
		LabelRules.Result result = LabelRules.apply(input.build());

		assertThat(result.errors()).isEmpty();
		assertThat(result.per100()).isEqualTo(new Nutrients(new BigDecimal("380.00"), new BigDecimal("3.33"),
				new BigDecimal("66.67"), new BigDecimal("1.67"), null, null));
		assertThat(result.servingSize()).isEqualTo(new BigDecimal("30.00"));
	}

	@Test
	void checksLimitsAfterConversion() {
		assertThat(errors(input().set("valuesPer", "200").set("kcal", "1900"))).isEmpty();
		assertThat(errors(input().set("valuesPer", "50").set("kcal", "476"))).extracting(InvalidField::field)
			.containsExactly("kcal");
	}

	// Warnings

	@ParameterizedTest
	@CsvSource({ "Skyr, 63, 11, 4, 0.2, , , ", "Skyr kJ, 264, 11, 4, 0.2, , , POSSIBLE_KJ_VALUE",
			"Skyr typing error, 630, 11, 4, 0.2, , , ENERGY_MISMATCH", "Oats, 372, 13.5, 58.7, 7, 10, , ",
			"Erythritol, 0, 0, 100, 0, , 100, ", "Xylitol, 240, 0, 100, 0, , 100, ",
			"Beer, 42, 0.5, 3.1, 0, , , ENERGY_MISMATCH",
			// 10 g protein are 40 kcal, so the absolute tolerance ends at 20 and 60.
			"Lower end, 20, 10, 0, 0, , , ", "Below, 19.99, 10, 0, 0, , , ENERGY_MISMATCH",
			"Upper end, 60, 10, 0, 0, , , ", "Above, 60.01, 10, 0, 0, , , ENERGY_MISMATCH",
			// 85 g protein are 340 kcal, and 15% of 400 kcal are 60.
			"Relative upper end, 400, 85, 0, 0, , , ", "Relative above, 400.01, 85, 0, 0, , , ENERGY_MISMATCH",
			// 25 g protein are 100 kcal, so the kJ range is 360 to 480.
			"kJ lower end, 360, 25, 0, 0, , , POSSIBLE_KJ_VALUE", "kJ below, 359.99, 25, 0, 0, , , ENERGY_MISMATCH",
			"kJ upper end, 480, 25, 0, 0, , , POSSIBLE_KJ_VALUE", "kJ above, 480.01, 25, 0, 0, , , ENERGY_MISMATCH",
			"Only energy, 21, 0, 0, 0, , , ENERGY_MISMATCH" })
	void warnsAboutImplausibleEnergy(String label, String kcal, String protein, String carbs, String fat,
			String fibre, String polyols, LabelWarning.Code expected) {
		Nutrients per100 = LabelRules
			.apply(input().set("kcal", kcal)
				.set("protein", protein)
				.set("carbs", carbs)
				.set("fat", fat)
				.set("fibre", fibre)
				.set("polyols", polyols)
				.build())
			.per100();

		assertThat(LabelRules.warnings(per100)).extracting(LabelWarning::code)
			.isEqualTo((expected != null) ? List.of(expected) : List.of());
	}

	private static List<InvalidField> errors(Input input) {
		return LabelRules.apply(input.build()).errors();
	}

	private static Input input() {
		return new Input();
	}

	/** A valid product that tests change field by field. */
	private static final class Input {

		private String name = "Example Product";

		private String brand;

		private Basis basis = Basis.G;

		private final Map<String, BigDecimal> numbers = new HashMap<>(
				Map.of("kcal", new BigDecimal("63"), "protein", new BigDecimal("11"), "carbs",
						new BigDecimal("4"), "fat", new BigDecimal("0.2")));

		Input name(String name) {
			this.name = name;
			return this;
		}

		Input brand(String brand) {
			this.brand = brand;
			return this;
		}

		Input basis(Basis basis) {
			this.basis = basis;
			return this;
		}

		Input set(String field, String value) {
			this.numbers.put(field, (value != null) ? new BigDecimal(value) : null);
			return this;
		}

		ProductInput build() {
			return new ProductInput(this.name, this.brand, this.basis, this.numbers.get("kcal"),
					this.numbers.get("protein"), this.numbers.get("carbs"), this.numbers.get("fat"),
					this.numbers.get("fibre"), this.numbers.get("polyols"), this.numbers.get("valuesPer"),
					this.numbers.get("servingSize"));
		}

	}

}
