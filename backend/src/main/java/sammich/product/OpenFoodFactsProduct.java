package sammich.product;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import tools.jackson.databind.JsonNode;

import sammich.common.Numbers;
import sammich.common.Texts;

/**
 * Reads a product of Open Food Facts as input for {@link LabelRules}, see "Barcode lookup" in
 * docs/ARCHITECTURE.md. Everything in it can be missing, wrong or hostile. A value that cannot be used
 * counts as missing.
 *
 * @param unitUnclear whether the source has values for grams, but a quantity in millilitres
 */
record OpenFoodFactsProduct(ProductInput input, boolean unitUnclear) {

	private static final int MAX_TEXT_LENGTH = 200;

	private static final BigDecimal HUNDRED = new BigDecimal("100");

	private static final BigDecimal KJ_PER_KCAL = new BigDecimal("4.184");

	static OpenFoodFactsProduct read(JsonNode product) {
		NutrientSet set = choose(product.path("nutrition").path("input_sets"));
		boolean quantityInMl = unit(product, "product_quantity_unit") == Basis.ML
				|| unit(product, "serving_quantity_unit") == Basis.ML;
		Basis basis = (set.unit() == Basis.ML || quantityInMl) ? Basis.ML : Basis.G;
		ProductInput input = new ProductInput(text(product.path("product_name")), brand(product.path("brands")), basis,
				set.kcal(), set.protein(), set.carbs(), set.fat(), set.fibre(), set.polyols(), set.amount(),
				servingSize(product, basis));
		return new OpenFoodFactsProduct(input, set.unit() == Basis.G && basis == Basis.ML);
	}

	/**
	 * The values of one set.
	 *
	 * @param order the smallest is preferred
	 * @param unit null for {@link #NONE}
	 */
	private record NutrientSet(int order, Basis unit, BigDecimal amount, BigDecimal kcal, BigDecimal protein,
			BigDecimal carbs, BigDecimal fat, BigDecimal fibre, BigDecimal polyols) {

		static final NutrientSet NONE = new NutrientSet(0, null, null, null, null, null, null, null, null);

		/** Four means complete. */
		long size() {
			return Stream.of(present(this.kcal), present(this.protein), present(this.carbs), present(this.fat))
				.filter(Boolean::booleanValue)
				.count();
		}

		private static boolean present(BigDecimal value) {
			return value != null;
		}

		/** Returns null if the set does not count. */
		static NutrientSet read(JsonNode set) {
			if (is(set, "source", "estimate") || !is(set, "preparation", "as_sold")) {
				return null;
			}
			if (is(set, "per", "100ml")) {
				return read(set, 0, Basis.ML, HUNDRED);
			}
			if (is(set, "per", "100g")) {
				return read(set, 1, Basis.G, HUNDRED);
			}
			Basis unit = OpenFoodFactsProduct.unit(set, "per_unit");
			BigDecimal amount = positive(set.path("per_quantity"));
			return (is(set, "per", "serving") && unit != null && amount != null) ? read(set, 2, unit, amount) : null;
		}

		private static NutrientSet read(JsonNode set, int order, Basis unit, BigDecimal amount) {
			JsonNode nutrients = set.path("nutrients");
			return new NutrientSet(order, unit, amount, kcal(nutrients), grams(nutrients, "proteins"),
					grams(nutrients, "carbohydrates"), grams(nutrients, "fat"), grams(nutrients, "fiber"),
					grams(nutrients, "polyols"));
		}

		private static BigDecimal kcal(JsonNode nutrients) {
			BigDecimal kcal = nutrient(nutrients, "energy-kcal", "kcal");
			BigDecimal kj = nutrient(nutrients, "energy-kj", "kJ");
			return (kcal != null || kj == null) ? kcal : kj.divide(KJ_PER_KCAL, 0, RoundingMode.HALF_UP);
		}

		private static BigDecimal grams(JsonNode nutrients, String name) {
			return nutrient(nutrients, name, "g");
		}

		private static BigDecimal nutrient(JsonNode nutrients, String name, String unit) {
			JsonNode nutrient = nutrients.path(name);
			return is(nutrient, "unit", unit) ? number(nutrient.path("value")) : null;
		}

	}

	private static NutrientSet choose(JsonNode sets) {
		if (!sets.isArray()) {
			return NutrientSet.NONE;
		}
		// Sorting keeps the order of equal sets.
		List<NutrientSet> usable = sets.values()
			.stream()
			.map(NutrientSet::read)
			.filter((set) -> set != null)
			.sorted(Comparator.comparingLong(NutrientSet::size).reversed().thenComparingInt(NutrientSet::order))
			.toList();
		return usable.isEmpty() ? NutrientSet.NONE : usable.getFirst();
	}

	private static BigDecimal servingSize(JsonNode product, Basis basis) {
		return (unit(product, "serving_quantity_unit") == basis) ? positive(product.path("serving_quantity")) : null;
	}

	private static String brand(JsonNode brands) {
		if (!brands.isString()) {
			return null;
		}
		return Stream.of(brands.stringValue().split(","))
			.map(OpenFoodFactsProduct::clean)
			.filter((brand) -> brand != null)
			.findFirst()
			.orElse(null);
	}

	private static String text(JsonNode text) {
		return text.isString() ? clean(text.stringValue()) : null;
	}

	/** Returns null if nothing is left. Halves of surrogate pairs cannot be stored, so they are removed too. */
	private static String clean(String text) {
		String visible = Texts.trim(text.codePoints()
			.filter((c) -> Character.getType(c) != Character.CONTROL && Character.getType(c) != Character.SURROGATE)
			.collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
			.toString());
		if (Texts.length(visible) > MAX_TEXT_LENGTH) {
			visible = Texts.trim(visible.substring(0, visible.offsetByCodePoints(0, MAX_TEXT_LENGTH)));
		}
		return visible.isEmpty() ? null : visible;
	}

	/** Returns null for every other unit. */
	private static Basis unit(JsonNode object, String field) {
		return is(object, field, "g") ? Basis.G : is(object, field, "ml") ? Basis.ML : null;
	}

	private static boolean is(JsonNode object, String field, String expected) {
		JsonNode value = object.path(field);
		return value.isString() && value.stringValue().equalsIgnoreCase(expected);
	}

	/** Returns null for a number that is too long. Writing 1e999999999 would exhaust the memory. */
	private static BigDecimal number(JsonNode value) {
		if (!value.isNumber()) {
			return null;
		}
		BigDecimal number = value.decimalValue();
		return Numbers.hasAllowedDigits(number) ? number : null;
	}

	private static BigDecimal positive(JsonNode value) {
		BigDecimal number = number(value);
		return (number != null && number.signum() > 0) ? number : null;
	}

}
