package sammich.targets;

import java.util.List;

import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.springframework.stereotype.Component;

import sammich.auth.Credential;
import sammich.common.JsonFields;
import sammich.mcp.Hints;
import sammich.mcp.InputSchema;
import sammich.mcp.McpTool;

@Component
class GetTargetsTool implements McpTool {

	private static final Tool DEFINITION = InputSchema.object().tool("get_targets", "Get targets", """
			Returns the daily targets for kcal, protein, carbs and fat with the day they start on.

			current are the targets that apply today, or null if there are none. upcoming are those that start later, the \
			next one first. history are those that started today or earlier, newest first and at most 100. Targets apply \
			until the next ones start. A value that is not set is null.""", Hints.READ_ONLY);

	private final TargetService targets;

	GetTargetsTool(TargetService targets) {
		this.targets = targets;
	}

	@Override
	public Tool definition() {
		return DEFINITION;
	}

	@Override
	public Object call(JsonFields fields, Credential credential) {
		fields.throwIfInvalid(List.of());
		return this.targets.history();
	}

}
