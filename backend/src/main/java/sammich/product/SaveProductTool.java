package sammich.product;

import java.util.List;
import java.util.UUID;

import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.springframework.stereotype.Component;

import sammich.auth.Credential;
import sammich.common.JsonFields;
import sammich.mcp.Hints;
import sammich.mcp.InputSchema;
import sammich.mcp.McpTool;

import static sammich.mcp.InputSchema.constant;
import static sammich.mcp.InputSchema.number;
import static sammich.mcp.InputSchema.positiveNumber;
import static sammich.mcp.InputSchema.text;
import static sammich.mcp.InputSchema.uuid;

@Component
class SaveProductTool implements McpTool {

	private static final Tool DEFINITION = InputSchema.object()
		.optional("productId", uuid("ID of the product to replace. Omitted for a new product."))
		.required("name", text("Product name without the brand.", 1, 200))
		.optional("brand", text("Brand or manufacturer.", 0, 200))
		.required("basis",
				constant("G if the label gives values for grams, ML if it gives them for millilitres.", Basis.class))
		.required("kcal", number("Energy in kcal, not kJ, for the amount in valuesPer."))
		.required("protein", number("Protein in g, for the amount in valuesPer."))
		.required("carbs", number("Carbohydrate in g including polyols, for the amount in valuesPer."))
		.required("fat", number("Fat in g, for the amount in valuesPer."))
		.optional("fibre", number("Fibre in g, for the amount in valuesPer. Omitted if the label does not give it."))
		.optional("polyols", number(
				"Polyols (sugar alcohols) in g, for the amount in valuesPer. Part of carbs. Omitted if the label does not give them."))
		.optional("valuesPer", positiveNumber(
				"Amount in g or ml that the values on the label refer to, for example 30 for values per 30 g serving. Default 100.",
				"10000"))
		.optional("servingSize", positiveNumber(
				"Size of one serving in g or ml. Needed to log this product in servings. Not affected by valuesPer.",
				"999999.99"))
		.tool("save_product", "Save product", """
				Saves a food product with the nutrition values of its label, or replaces all values of an existing one.

				The values are passed on as they are on the label, together with the amount they refer to in valuesPer. \
				The server converts them to values per 100 g or 100 ml. The energy value is kcal, not kJ.

				Without productId a new product is created; search_products shows whether it already exists. With \
				productId all values of that product are replaced, and omitted optional values are removed. Meals that \
				were already logged do not change.

				The result has the status SAVED with the product, or DUPLICATE if another product already has this name \
				and brand. Then nothing was stored, and candidates contains the existing product. warnings are meant for \
				the user: they say that the saved values look wrong, for example because kJ was read as kcal.""",
				Hints.DESTRUCTIVE);

	private final ProductService products;

	SaveProductTool(ProductService products) {
		this.products = products;
	}

	enum Status {

		SAVED, DUPLICATE

	}

	/** @param product null for a duplicate */
	record Result(Status status, Product product, List<LabelWarning> warnings, List<Candidate> candidates) {
	}

	@Override
	public Tool definition() {
		return DEFINITION;
	}

	@Override
	public Object call(JsonFields fields, Credential credential) {
		UUID id = fields.uuid("productId");
		ProductInput input = ProductController.readFields(fields);
		fields.throwIfInvalid(this.products.validate(input));
		return switch ((id != null) ? this.products.replace(id, input) : this.products.create(input)) {
			case SaveResult.Saved saved -> new Result(Status.SAVED, saved.product(), saved.warnings(), List.of());
			case SaveResult.Duplicate duplicate ->
				new Result(Status.DUPLICATE, null, List.of(), duplicate.candidates());
		};
	}

}
