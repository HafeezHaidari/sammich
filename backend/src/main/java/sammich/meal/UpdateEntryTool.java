package sammich.meal;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.springframework.stereotype.Component;

import sammich.auth.Credential;
import sammich.common.InvalidField;
import sammich.common.JsonFields;
import sammich.mcp.Hints;
import sammich.mcp.InputSchema;
import sammich.mcp.McpTool;

import static sammich.mcp.InputSchema.positiveNumber;
import static sammich.mcp.InputSchema.text;

@Component
class UpdateEntryTool implements McpTool {

	private static final Tool DEFINITION = InputSchema.object()
		.required("entryId", text("ID of the entry, from log_meal or get_day.", "uuid"))
		.optional("amount", positiveNumber(
				"New amount, in the given unit. Only for entries with a product. It must result in 0.01 to 10,000 g or ml."))
		.optional("unit", LogMealTool.unit())
		.optional("eatenAt", LogMealTool.eatenAt("New time of the meal. It can move the entry to another day."))
		.optional("estimate", LogMealTool
			.estimate("New description and totals, which replace all previous ones. Only for estimated entries."))
		.tool("update_entry", "Update entry", """
				Corrects one logged entry. Omitted fields stay as they are, and at least one must be given besides entryId.

				For an entry with a product, amount changes how much was eaten, and the server recalculates the values from \
				those the product had when the entry was logged. For an estimate, estimate replaces the description and all \
				values. eatenAt works for both.

				The result contains the changed entry and the summary of the day it belongs to now, with the values \
				consumed and remaining for the user.""",
				Hints.DESTRUCTIVE_IDEMPOTENT);

	private final EntryService entries;

	UpdateEntryTool(EntryService entries) {
		this.entries = entries;
	}

	@Override
	public Tool definition() {
		return DEFINITION;
	}

	@Override
	public Object call(JsonFields fields, Credential credential) {
		EntryInput input = EntryController.readFields(fields);
		List<InvalidField> errors = new ArrayList<>(EntryController.validate(this.entries, fields, input));
		UUID id = fields.uuid("entryId");
		if (id == null) {
			errors.add(new InvalidField("entryId", "is required"));
		}
		fields.throwIfInvalid(errors);
		return this.entries.edit(id, input);
	}

}
