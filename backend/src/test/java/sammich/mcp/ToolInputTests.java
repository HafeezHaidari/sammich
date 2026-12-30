package sammich.mcp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Invalid input. The error names the field, and nothing is stored. */
class ToolInputTests extends McpTests {

	/** Columns: tool, arguments, all expected errors separated by a slash. */
	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			save_product    | {"name": "A", "basis": "G", "kcal": 1, "protein": 1, "carbs": 1, "fat": 1, "fiber": 1} | fiber: is not a known field
			save_product    | {"name": "A", "basis": "G", "kcal": "1", "protein": 1, "carbs": 1, "fat": 1} | kcal: must be a number
			save_product    | {"productId": 5, "name": "A", "basis": "g", "kcal": 1, "protein": 1, "carbs": 1, "fat": 1} | productId: must be a UUID / basis: must be G or ML
			save_product    | {"name": "A", "basis": "G", "protein": 1, "carbs": 1, "fat": 1} | kcal: is required
			save_product    | {"brand": 5, "x": null} | brand: must be a text / name: is required / basis: is required / kcal: is required / protein: is required / carbs: is required / fat: is required / x: is not a known field
			search_products | {"name": "Skyr"} | name: is not a known field
			search_products | {"query": 5, "limit": "5"} | query: must be a text / limit: must be a whole number
			search_products | {"limit": 2.5} | limit: must be a whole number
			search_products | {"limit": 1e1000000000} | limit: must be a whole number
			search_products | {"query": " ", "limit": 21, "x": 1} | query: must have 1 to 200 characters / limit: must be between 1 and 20 / x: is not a known field
			log_meal        | {} | items: is required
			log_meal        | {"items": {}, "key": "12345678"} | items: must be an array / key: is not a known field
			log_meal        | {"items": [5]} | items[0]: must be an object
			log_meal        | {"items": [{}]} | items[0].productId: is required if there is no estimate / items[0].amount: is required
			log_meal        | {"items": [{"productId": "00000000-0000-0000-0000-000000000099", "amount": "5", "name": "A"}]} | items[0].amount: must be a number / items[0].name: is not a known field
			log_meal        | {"items": [{"productId": "00000000-0000-0000-0000-000000000099"}]} | items[0].amount: is required
			log_meal        | {"items": [{"productId": "00000000-0000-0000-0000-000000000099", "amount": 5}]} | items[0].productId: is not a known product
			log_meal        | {"items": [{"estimate": {"description": "A", "kcal": 1, "protein": 1, "carbs": 1, "fat": 1, "fibre": 1}}]} | items[0].estimate.fibre: is not a known field
			log_meal        | {"items": [{"estimate": {"description": 5, "kcal": true, "protein": 1, "carbs": 1}}]} | items[0].estimate.description: must be a text / items[0].estimate.kcal: must be a number / items[0].estimate.fat: is required
			log_meal        | {"items": [{"estimate": "A"}]} | items[0].estimate: must be an object
			log_meal        | {"idempotencyKey": "short", "eatenAt": "now", "items": []} | eatenAt: must be a valid date and time such as 2026-12-29T08:15:00 or 2026-12-29T08:15:00+01:00 / idempotencyKey: must have 8 to 100 characters / items: must have 1 to 30 items
			get_day         | {"day": "2026-12-29"} | day: is not a known field
			get_day         | {"date": 20261229} | date: must be a text
			get_day         | {"date": "29.12.2026"} | date: must be a valid date in the format 2026-12-29
			get_day         | {"date": "1999-12-31"} | date: must be between 2000-01-01 and 2099-12-31
			update_entry    | {} | null: At least one of amount, eatenAt and estimate must be set / entryId: is required
			update_entry    | {"amount": 5} | entryId: is required
			update_entry    | {"entryId": "x", "amount": 5, "date": "x"} | entryId: must be a UUID / date: is not a known field
			update_entry    | {"entryId": "x"} | entryId: must be a UUID / null: At least one of amount, eatenAt and estimate must be set
			update_entry    | {"entryId": "00000000-0000-0000-0000-000000000099", "amount": "5"} | amount: must be a number
			update_entry    | {"entryId": "00000000-0000-0000-0000-000000000099", "estimate": {"kcal": "1", "x": 1}} | estimate.kcal: must be a number / estimate.description: is required / estimate.protein: is required / estimate.carbs: is required / estimate.fat: is required / estimate.x: is not a known field
			delete_entry    | {} | entryId: is required
			delete_entry    | {"entryId": 5, "id": 5} | entryId: must be a UUID / id: is not a known field
			set_targets     | {"kcal": 2200, "fibre": 30} | fibre: is not a known field
			set_targets     | {"kcal": "2200"} | kcal: must be a number
			set_targets     | {"kcal": 0, "fat": 100001} | kcal: must be at least 800 and at most 100000 / fat: must be at least 0.1 and at most 100000
			set_targets     | {"energy": 2200} | null: At least one of kcal, protein, carbs and fat must be set / energy: is not a known field
			set_targets     | {"kcal": 799} | kcal: must be at least 800, because eating less is safe only under medical supervision
			set_targets     | {"effectiveFrom": "2027-01-01"} | null: At least one of kcal, protein, carbs and fat must be set
			set_targets     | {"kcal": 2200, "effectiveFrom": 5} | effectiveFrom: must be a text
			set_targets     | {"kcal": 2200, "effectiveFrom": "tomorrow"} | effectiveFrom: must be a valid date in the format 2026-12-29
			set_targets     | {"kcal": 2200, "effectiveFrom": "2026-12-28", "x": 1} | effectiveFrom: must be between today, 2026-12-29, and 365 days ahead, 2027-12-29. Past days keep their targets / x: is not a known field
			get_targets     | {"date": "2026-12-29"} | date: is not a known field
			suggest_targets | {} | heightCm: is required / weightKg: is required / birthYear: is required / sexForFormula: is required / activityLevel: is required / goal: is required
			suggest_targets | {"heightCm": 180, "weightKg": 85, "birthYear": 1990, "sexForFormula": "MALE", "activityLevel": "LIGHT", "goal": "LOSE"} | weeklyRateKg: is required for LOSE
			suggest_targets | {"heightCm": 180, "weightKg": 85, "birthYear": 1990, "sexForFormula": "MALE", "activityLevel": "LIGHT", "goal": "MAINTAIN", "bodyFat": 20} | bodyFat: is not a known field
			suggest_targets | {"heightCm": "180", "weightKg": true, "birthYear": "1990", "sexForFormula": "male", "activityLevel": 1.6, "goal": "lose", "weeklyRateKg": "0.5"} | heightCm: must be a number / weightKg: must be a number / birthYear: must be a whole number / sexForFormula: must be FEMALE or MALE / activityLevel: must be SEDENTARY or LIGHT or MODERATE or HIGH / goal: must be LOSE or MAINTAIN or GAIN / weeklyRateKg: must be a number
			suggest_targets | {"heightCm": 180, "weightKg": 85, "birthYear": 1990, "sexForFormula": "MALE", "activityLevel": "LIGHT", "goal": "LOSE", "weeklyRateKg": "0.5"} | weeklyRateKg: must be a number
			suggest_targets | {"heightCm": 1e1000000000, "weightKg": 1e-1000000000, "birthYear": 1990.5, "sexForFormula": "MALE", "activityLevel": "LIGHT", "goal": "MAINTAIN"} | heightCm: must have at most 10 digits before and 20 after the decimal point / weightKg: must have at most 10 digits before and 20 after the decimal point / birthYear: must be a whole number
			""")
	void invalidInputIsRejectedWithPath(String tool, String arguments, String expected) {
		assertThat(errorsOf(tool, arguments)).containsExactlyInAnyOrder(expected.split(" / "));

		for (String table : new String[] { "product", "meal_log", "meal_entry", "targets" }) {
			assertThat(count(table)).isZero();
		}
	}

	@Test
	void missingArgumentsCountAsEmpty() {
		String call = "{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"tools/call\", \"params\": {\"name\": \"%s\"}}";

		assertThat(json(raw(call.formatted("get_day"))).path("result").path("isError").booleanValue()).isFalse();
		assertThat(raw(call.formatted("log_meal")).body()).contains("items", "is required", "\"isError\":true");
	}

}
