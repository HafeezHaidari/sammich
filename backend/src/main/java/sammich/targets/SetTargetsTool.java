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

import static sammich.mcp.InputSchema.number;
import static sammich.mcp.InputSchema.positiveNumber;
import static sammich.mcp.InputSchema.text;

@Component
class SetTargetsTool implements McpTool {

	private static final Tool DEFINITION = InputSchema.object()
		.optional("kcal", number("Energy per day in kcal, not kJ. Rounded to 1 decimal.", TargetRules.MIN_KCAL,
				TargetRules.MAX_TARGET))
		.optional("protein", target("Protein per day in g."))
		.optional("carbs", target("Carbohydrate per day in g."))
		.optional("fat", target("Fat per day in g."))
		.optional("effectiveFrom", text("First day the targets apply to, in the format 2026-12-29, from today to "
				+ TargetRules.MAX_DAYS_AHEAD + " days ahead. Omitted for today in the user's timezone.", "date"))
		.tool("set_targets", "Set targets", """
				Saves daily targets that apply from a day on, today by default. Past days keep their targets, and targets \
				that start later stay as they are.

				It is called only after the user has explicitly agreed to the values. suggest_targets \
				calculates a suggestion.

				Omitted values are taken from the targets that apply on the first day, and at least one must be given. A \
				target cannot be removed with this tool.

				The result contains all targets that apply from that day on, and the summary of today with the values \
				consumed and remaining for the user. warnings are meant for the user: they say that the energy does not fit \
				the other values or is very low.""",
				Hints.DESTRUCTIVE_IDEMPOTENT);

	private final TargetService targets;

	private final DayService days;

	SetTargetsTool(TargetService targets, DayService days) {
		this.targets = targets;
		this.days = days;
	}

	record Result(Targets targets, List<TargetWarning> warnings, DaySummary day) {
	}

	private static Map<String, Object> target(String description) {
		return positiveNumber(description + " Rounded to 1 decimal.", TargetRules.MAX_TARGET.toPlainString());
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
		SavedTargets saved = this.targets.change(input);
		return new Result(saved.targets(), saved.warnings(), this.days.today());
	}

}
