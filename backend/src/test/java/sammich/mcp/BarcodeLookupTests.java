package sammich.mcp;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Value;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** What becomes of the answers of Open Food Facts. */
class BarcodeLookupTests extends BarcodeToolTests {

	private static final String SKYR = set("100g", 100, "g", "packaging", nutrients("63", "11"));

	@Value("${spring.ai.mcp.server.version}")
	private String version;

	@Test
	void suggestsAProductThatCanBeSavedUnchanged() {
		answer(200, withSets("\"serving_quantity\": 150, \"serving_quantity_unit\": \"g\"", new String[] { SKYR }));

		String result = callText("lookup_barcode", LOOKUP);

		assertThat(result).isEqualTo("""
				{"status":"FOUND","product":{"name":"Skyr Natur","brand":"Example Dairy","basis":"G","kcal":63,\
				"protein":11,"carbs":4,"fat":0.2,"fibre":null,"polyols":null,"valuesPer":100,"servingSize":150},\
				"problems":[],"warnings":[],\
				"source":{"name":"Open Food Facts","url":"https://world.openfoodfacts.org/product/4000000000006"}}""");
		assertThat(count("product")).isZero();
		JsonNode saved = save(this.json.readTree(result).path("product"));
		assertThat(saved.path("name").asString()).isEqualTo("Skyr Natur");
		assertThat(saved.path("per100").path("kcal").decimalValue()).isEqualByComparingTo("63");
		assertThat(saved.path("servingSize").decimalValue()).isEqualByComparingTo("150");
	}

	@Test
	void suggestsValuesPerServingThatCanBeSavedUnchanged() {
		answer(200, withSets(set("serving", 20, "g", "manufacturer",
				nutrients("12.6", "2.2").replace("\"value\": 4}", "\"value\": 0.8}").replace("0.2", "0.04"))));

		JsonNode product = lookup("FOUND");

		assertNumbers(product, "valuesPer", "20", "kcal", "12.6", "protein", "2.2");
		JsonNode saved = save(product);
		assertNumbers(saved.path("per100"), "kcal", "63", "protein", "11", "carbs", "4", "fat", "0.2");
	}

	@Test
	void sendsOnlyTheBarcodeAndTheVersion() {
		answer(200, withSets(SKYR));

		callText("lookup_barcode", "{\"barcode\": \" 4-000000 000006\"}");

		assertThat(requests).hasSize(1);
		Request request = requests.getFirst();
		assertThat(request.method()).isEqualTo("GET");
		assertThat(request.uri()).isEqualTo("/api/v3.6/product/4000000000006"
				+ "?fields=product_name,brands,nutrition,product_quantity_unit,serving_quantity,serving_quantity_unit");
		assertThat(this.version).matches("\\d+\\.\\d+\\.\\d+(-SNAPSHOT)?");
		assertThat(request.headers().get("User-Agent")).containsExactly("Sammich/" + this.version);
		assertThat(request.headers().get("Host")).containsExactly(address().substring("http://".length()));
		assertThat(request.headers().keySet()).isSubsetOf("User-agent", "Host", "Connection", "Content-length");
	}

	@ParameterizedTest
	@ValueSource(strings = { "40000008", "400000000008", "4000000000006", "14000000000003" })
	void acceptsEveryLength(String barcode) {
		answer(200, withSets(SKYR));

		JsonNode result = callJson("lookup_barcode", "{\"barcode\": \"" + barcode + "\"}");

		assertThat(result.path("status").asString()).isEqualTo("FOUND");
		assertThat(result.path("source").path("url").asString()).endsWith("/product/" + barcode);
		assertThat(requests.getFirst().uri()).startsWith("/api/v3.6/product/" + barcode + "?");
	}

	@Test
	void invalidBarcodeSendsNothing() {
		String invalid = "barcode: must have 8, 12, 13 or 14 digits, and the last one must be the right check digit";
		for (String barcode : List.of("", "4000000000007", "400000000000A", "400000000000", "4000000", "../../x",
				"\u0664\u0660\u0660\u0660\u0660\u0660\u0660\u0660\u0660\u0660\u0660\u0660\u0666")) {
			assertThat(errorsOf("lookup_barcode", "{\"barcode\": \"" + barcode + "\"}")).as(barcode)
				.containsExactly(invalid);
		}
		assertThat(errorsOf("lookup_barcode", "{}")).containsExactly("barcode: is required");
		assertThat(errorsOf("lookup_barcode", "{\"barcode\": 4000000000006}")).containsExactly("barcode: must be a text");
		assertThat(errorsOf("lookup_barcode", LOOKUP.replace("}", ", \"name\": \"x\"}")))
			.containsExactly("name: is not a known field");
		assertThat(requests).isEmpty();
	}

	@Test
	void unknownProduct() {
		answer(404, "{\"errors\": [], \"result\": {\"id\": \"product_not_found\"}, \"status\": \"failure\"}");

		assertThat(callText("lookup_barcode", LOOKUP)).isEqualTo(UNAVAILABLE.replace("UNAVAILABLE", "NOT_FOUND"));
	}

	@Test
	void firstCompleteSetWinsInTheOrderOfUnits() {
		String serving = set("serving", 150, "g", "packaging", nutrients("94", "16"));
		String millilitres = set("100ml", 100, "ml", "packaging", nutrients("61", "10"));
		String estimate = set("100ml", 100, "ml", "estimate", nutrients("60", "9"));
		String prepared = set("100ml", 100, "ml", "packaging", nutrients("59", "8")).replace("as_sold", "prepared");
		String incomplete = set("100ml", 100, "ml", "packaging",
				nutrients("58", "7").replace("\"fat\"", "\"other\""));

		answer(200, withSets(estimate, prepared, incomplete, serving, SKYR, millilitres,
				set("100ml", 100, "ml", "manufacturer", nutrients("62", "10"))));
		assertNumbers(lookup("FOUND"), "kcal", "61");
		answer(200, withSets(estimate, prepared, incomplete, serving, SKYR));
		assertNumbers(lookup("FOUND"), "kcal", "63", "valuesPer", "100");
		answer(200, withSets(estimate, prepared, incomplete, serving));
		assertNumbers(lookup("FOUND"), "kcal", "94", "valuesPer", "150");
	}

	@Test
	void incompleteSetsAreNeverMixed() {
		String two = set("100ml", 100, "ml", "packaging",
				nutrient("energy-kcal", "kcal", "50") + ", " + nutrient("proteins", "g", "3"));
		String three = nutrient("proteins", "g", "11") + ", " + nutrient("carbohydrates", "g", "4") + ", "
				+ nutrient("fat", "g", "0.2");

		answer(200, withSets(two, set("serving", 30, "g", "packaging", three.replace("11", "12")),
				set("100g", 100, "g", "packaging", three)));
		JsonNode result = lookup();

		assertThat(result.path("status").asString()).isEqualTo("INCOMPLETE");
		assertThat(problems(result)).containsExactly("kcal: is required");
		assertThat(result.path("product").path("kcal").isNull()).isTrue();
		assertThat(result.path("product").path("basis").asString()).isEqualTo("G");
		assertNumbers(result.path("product"), "protein", "11", "valuesPer", "100");
		assertThat(result.path("source").path("url").asString()).endsWith(BARCODE);
	}

	@Test
	void productWithoutUsableSet() {
		answer(200, withSets(set("100g", 100, "g", "estimate", nutrients("63", "11")),
				set("serving", 0, "g", "packaging", nutrients("63", "11")),
				set("serving", 1, "piece", "packaging", nutrients("63", "11")),
				set("1kg", 1, "g", "packaging", nutrients("63", "11"))));
		JsonNode result = lookup();

		assertThat(result.path("status").asString()).isEqualTo("INCOMPLETE");
		assertThat(problems(result)).containsExactly("kcal: is required", "protein: is required", "carbs: is required",
				"fat: is required");
		assertThat(result.path("warnings")).isEmpty();
		assertThat(result.path("product").path("name").asString()).isEqualTo("Skyr Natur");
		assertThat(result.path("product").path("valuesPer").isNull()).isTrue();

		// Every field is missing.
		answer(200, found(""));
		assertThat(problems(lookup())).contains("name: is required", "kcal: is required");
	}

	@Test
	void energyInKilojoulesIsConvertedOnlyWithoutKilocalories() {
		String withoutKcal = nutrients("63", "11").replace("energy-kcal", "other");
		answer(200, withSets(set("100g", 100, "g", "packaging",
				withoutKcal + ", " + nutrient("energy-kj", "kJ", "266"))));
		// 63.57…
		assertNumbers(lookup("FOUND"), "kcal", "64");

		answer(200, withSets(set("100g", 100, "g", "packaging",
				nutrients("63", "11") + ", " + nutrient("energy-kj", "kJ", "300"))));
		assertNumbers(lookup("FOUND"), "kcal", "63");
	}

	@Test
	void valueWithAnotherUnitIsMissing() {
		answer(200, withSets(set("100g", 100, "g", "packaging", nutrients("63", "11").replace(
				"\"proteins\": {\"unit\": \"g\"", "\"proteins\": {\"unit\": \"mg\""))));

		assertThat(problems(lookup())).containsExactly("protein: is required");
	}

	@Test
	void fibreAndPolyols() {
		answer(200, withSets(set("100g", 100, "g", "packaging", nutrients("65", "11") + ", "
				+ nutrient("fiber", "g", "1.5") + ", " + nutrient("polyols", "g", "0.5"))));

		assertNumbers(lookup("FOUND"), "fibre", "1.5", "polyols", "0.5");
	}

	@Test
	void drinkWithValuesForGrams() {
		for (String unit : List.of("\"product_quantity_unit\": \"ml\"", "\"serving_quantity_unit\": \"ml\"")) {
			answer(200, withSets(unit + ", \"serving_quantity\": 330", new String[] { SKYR }));
			JsonNode result = lookup();

			assertThat(result.path("status").asString()).isEqualTo("FOUND");
			assertThat(result.path("product").path("basis").asString()).isEqualTo("ML");
			assertThat(codes(result)).containsExactly("UNIT_UNCLEAR");
			assertThat(result.path("product").path("servingSize").isNull()).isEqualTo(!unit.contains("serving"));
		}
	}

	@Test
	void drinkWithValuesForMillilitres() {
		answer(200, withSets("\"serving_quantity\": 30, \"serving_quantity_unit\": \"g\"",
				new String[] { set("100ml", 100, "ml", "packaging", nutrients("63", "11")) }));
		JsonNode result = lookup();

		assertThat(result.path("product").path("basis").asString()).isEqualTo("ML");
		assertThat(result.path("warnings")).isEmpty();
		// Its unit is not that of the basis.
		assertThat(result.path("product").path("servingSize").isNull()).isTrue();
	}

	@Test
	void warnsLikeSaveProduct() {
		answer(200, withSets(set("100g", 100, "g", "packaging", nutrients("266", "11"))));
		assertThat(codes(lookup())).containsExactly("POSSIBLE_KJ_VALUE");

		answer(200, withSets(set("100g", 100, "g", "packaging", nutrients("150", "11"))));
		assertThat(codes(lookup())).containsExactly("ENERGY_MISMATCH");
	}

	@Test
	void impossibleValuesAreProblems() {
		answer(200, withSets(set("100g", 100, "g", "packaging", nutrients("2252", "-3"))));
		JsonNode result = lookup();

		assertThat(result.path("status").asString()).isEqualTo("INCOMPLETE");
		assertThat(problems(result)).containsExactly("protein: must not be negative",
				"kcal: must be at most 950 per 100 g");
		assertThat(errorsOf("save_product", result.path("product").toString())).isEqualTo(problems(result));
	}

	@Test
	void textsAreCleanedAndCut() {
		String product = withSets(SKYR);
		answer(200, product.replace("Skyr Natur", "\\u0000 Sky\\u001br\\n \\ud800" + "\ud83c\udf53".repeat(10_000))
			.replace("Example Dairy, ", " , \\u0007Example Dairy ,"));
		JsonNode result = lookup("FOUND");

		assertThat(result.path("name").asString()).isEqualTo("Skyr " + "\ud83c\udf53".repeat(195));
		assertThat(result.path("brand").asString()).isEqualTo("Example Dairy");
		save(result);

		answer(200, product.replace("Skyr Natur", "x".repeat(100_000)));
		assertThat(lookup("FOUND").path("name").asString()).isEqualTo("x".repeat(200));
	}

	private JsonNode save(JsonNode product) {
		JsonNode result = callJson("save_product", product.toString());
		assertThat(result.path("status").asString()).isEqualTo("SAVED");
		assertThat(count("product")).isEqualTo(1);
		return result.path("product");
	}

	/** @param expected pairs of a field and its value */
	private static void assertNumbers(JsonNode object, String... expected) {
		for (int i = 0; i < expected.length; i += 2) {
			assertThat(object.path(expected[i]).decimalValue()).as(expected[i])
				.isEqualByComparingTo(new BigDecimal(expected[i + 1]));
		}
	}

	private static List<String> problems(JsonNode result) {
		List<String> problems = new ArrayList<>();
		for (JsonNode problem : result.path("problems")) {
			assertThat(problem.propertyNames()).containsExactly("field", "message");
			problems.add(problem.path("field").asString("null") + ": " + problem.path("message").asString());
		}
		return problems;
	}

	private static List<String> codes(JsonNode result) {
		List<String> codes = new ArrayList<>();
		result.path("warnings").forEach((warning) -> {
			assertThat(warning.path("message").asString()).isNotBlank();
			codes.add(warning.path("code").asString());
		});
		return codes;
	}

}
