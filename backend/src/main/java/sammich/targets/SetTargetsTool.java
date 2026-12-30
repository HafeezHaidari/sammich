package sammich.targets;

import java.util.List;
import java.util.Map;

import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.springframework.stereotype.Component;

import sammich.auth.Credential;
import sammich.common.JsonFields;
import sammich.mcp.Hints;
import sammich.mcp.InputSchema;
import sammich.mcp.McpTool;
import sammich.meal.DayService;
import sammich.meal.DaySummary;

import static sammich.mcp.InputSchema.positiveNumber;

@Component
class SetTargetsTool implements McpTool {

	private static final Tool DEFINITION = InputSchema.object()
		.optional("kcal", target("Energy per day in kcal, not kJ."))
		.optional("protein", target("Protein per day in g."))
		.optional("carbs", target("Carbohydrate per day in g."))
		.optional("fat", target("Fat per day in g."))
		.tool("set_targets", "Set targets", """
				Changes the daily targets from today on. Past days keep their targets.

				Omitted values stay as they are, and at least one must be given. A target cannot be removed with this tool.

				The result contains all targets that apply now, and the summary of today with the values consumed and \
				remaining for the user.""",
				Hints.DESTRUCTIVE_IDEMPOTENT);

	private final TargetService targets;

	private final DayService days;

	SetTargetsTool(TargetService targets, DayService days) {
		this.targets = targets;
		this.days = days;
	}

	record Result(Targets targets, DaySummary day) {
	}

	private static Map<String, Object> target(String description) {
		return positiveNumber(description + " Rounded to 1 decimal.", "100000");
	}

	@Override
	public Tool definition() {
		return DEFINITION;
	}

	@Override
	public Object call(JsonFields fields, Credential credential) {
		TargetsInput input = TargetController.readFields(fields);
		// If the only field has a wrong type, the input is empty, but the client did send something.
		fields.throwIfInvalid(fields.hasUnreadableFields() ? this.targets.validate(input)
				: this.targets.validateChange(input));
		Targets changed = this.targets.change(input);
		// The day of the change, even if midnight has passed since.
		return new Result(changed, this.days.summary(changed.effectiveFrom()));
	}

}
