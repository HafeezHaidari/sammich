package sammich.product;

import java.util.List;

import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.springframework.stereotype.Component;

import sammich.auth.Credential;
import sammich.common.JsonFields;
import sammich.mcp.Hints;
import sammich.mcp.InputSchema;
import sammich.mcp.McpTool;

import static sammich.mcp.InputSchema.integer;
import static sammich.mcp.InputSchema.text;

@Component
class SearchProductsTool implements McpTool {

	private static final Tool DEFINITION = InputSchema.object()
		.optional("query", text(
				"Product name, brand or a part of them. Small spelling differences are found too. Omitted for the most recently logged products.",
				1, 200))
		.optional("limit", integer("Maximum number of products. Default 5.", 1, 20))
		.tool("search_products", "Search products", """
				Finds saved products by name or brand, with their ID, values per 100 g or 100 ml, serving size, and when \
				and in which amount they were last logged. Without a query it returns the most recently logged products.

				This is how a product is found before it is logged with log_meal, and before a new one is saved with \
				save_product. The best match comes first. When several candidates fit, the user decides which one is meant.""",
				Hints.READ_ONLY);

	private final ProductService products;

	SearchProductsTool(ProductService products) {
		this.products = products;
	}

	@Override
	public Tool definition() {
		return DEFINITION;
	}

	@Override
	public Object call(JsonFields fields, Credential credential) {
		String query = fields.text("query");
		Integer limit = fields.integer("limit");
		fields.throwIfInvalid(this.products.validateSearch(query, limit));
		return new ProductController.SearchResponse(this.products.search(query, limit));
	}

}
