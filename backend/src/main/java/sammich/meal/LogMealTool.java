package sammich.meal;

import java.util.Map;

import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.springframework.stereotype.Component;

import sammich.auth.Credential;
import sammich.common.JsonFields;
import sammich.mcp.Hints;
import sammich.mcp.InputSchema;
import sammich.mcp.McpTool;

import static sammich.mcp.InputSchema.array;
import static sammich.mcp.InputSchema.constant;
import static sammich.mcp.InputSchema.number;
import static sammich.mcp.InputSchema.positiveNumber;
import static sammich.mcp.InputSchema.text;
import static sammich.mcp.InputSchema.uuid;

@Component
class LogMealTool implements McpTool {

	private static final Tool DEFINITION = InputSchema.object()
		.optional("idempotencyKey", text(
				"Identifies this meal, so that a retry does not store it twice. Each meal gets a new key. Only a retry of the same call reuses it.",
				8, 100))
		.optional("eatenAt", eatenAt("When the meal was eaten. Omitted for a meal eaten now."))
		.required("items", array("What was eaten. Each item has either productId and amount, or estimate.", 30,
				InputSchema.object()
					.optional("productId", uuid("ID of a product from search_products or save_product."))
					.optional("amount", positiveNumber(
							"Amount eaten, in the given unit. Required with productId, not allowed with estimate. It must result in 0.01 to 10,000 g or ml."))
					.optional("unit", unit())
					.optional("estimate",
							estimate("Estimated totals for food without a fitting product. Not combined with productId."))))
		.tool("log_meal", "Log meal", """
				Logs a meal with one or more items. Either all items are stored or none.

				An item is a saved product with the amount eaten, in g or ml or in servings. The server calculates its \
				values. Products are identified by ID, which search_products finds; when several candidates fit, the user \
				decides. For food without a fitting product, an item can be an estimate with a description and the total \
				values. Estimates are marked as such, and the user should know that the values are estimated.

				The result contains the logged entries and the summary of the day with the values consumed and remaining \
				for the user. replayed is true if the idempotency key was already used for the same meal, so nothing new \
				was stored. possibleDuplicateOf is set if the same meal was already logged within the last 10 minutes. \
				The new one is stored anyway, and the user can say whether it was meant twice.""",
				Hints.ADDS_DATA);

	private final MealService meals;

	LogMealTool(MealService meals) {
		this.meals = meals;
	}

	static Map<String, Object> eatenAt(String description) {
		return text(description
				+ " ISO 8601 date and time, for example 2026-12-29T08:15:00. A time without offset is read in the user's timezone. At most 24 hours in the future.");
	}

	static Map<String, Object> unit() {
		return constant(
				"Unit of amount: BASE for g or ml, depending on the product, SERVING for servings of the product's serving size. Default BASE.",
				Unit.class);
	}

	static Map<String, Object> estimate(String description) {
		return InputSchema.object()
			.required("description", text("What was eaten, for example Banana.", 1, 200))
			.required("kcal", number("Energy of the whole portion in kcal, not kJ.", "10000"))
			.required("protein", number("Protein of the whole portion in g.", "1000"))
			.required("carbs", number("Carbohydrate of the whole portion in g.", "1000"))
			.required("fat", number("Fat of the whole portion in g.", "1000"))
			.property(description);
	}

	@Override
	public Tool definition() {
		return DEFINITION;
	}

	@Override
	public Object call(JsonFields fields, Credential credential) {
		MealInput input = MealController.readFields(fields);
		fields.throwIfInvalid(this.meals.validate(input));
		return MealController.loggedOrThrow(this.meals.log(input, credential.id()));
	}

}
