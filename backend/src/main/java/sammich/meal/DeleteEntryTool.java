package sammich.meal;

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

import static sammich.mcp.InputSchema.text;

@Component
class DeleteEntryTool implements McpTool {

	private static final Tool DEFINITION = InputSchema.object()
		.required("entryId", text("ID of the entry, from log_meal or get_day.", "uuid"))
		.tool("delete_entry", "Delete entry", """
				Deletes one logged entry permanently. Other entries of the same meal stay.

				The result contains the deleted entry, so that it can be logged again, and the summary of its day with the \
				values consumed and remaining for the user.""",
				Hints.DESTRUCTIVE);

	private final EntryService entries;

	DeleteEntryTool(EntryService entries) {
		this.entries = entries;
	}

	@Override
	public Tool definition() {
		return DEFINITION;
	}

	@Override
	public Object call(JsonFields fields, Credential credential) {
		UUID id = fields.uuid("entryId");
		fields.throwIfInvalid((id != null) ? List.of() : List.of(new InvalidField("entryId", "is required")));
		return this.entries.delete(id);
	}

}
