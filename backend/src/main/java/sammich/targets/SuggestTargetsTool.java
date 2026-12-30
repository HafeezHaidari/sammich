package sammich.targets;

import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.springframework.stereotype.Component;

import sammich.auth.Credential;
import sammich.common.JsonFields;
import sammich.mcp.Hints;
import sammich.mcp.InputSchema;
import sammich.mcp.McpTool;
import sammich.targets.SuggestionRules.ActivityLevel;
import sammich.targets.SuggestionRules.Goal;
import sammich.targets.SuggestionRules.Sex;

import static sammich.mcp.InputSchema.constant;
import static sammich.mcp.InputSchema.integer;
import static sammich.mcp.InputSchema.number;
import static sammich.mcp.InputSchema.positiveNumber;

@Component
class SuggestTargetsTool implements McpTool {

	private static final Tool DEFINITION = InputSchema.object()
		.required("heightCm",
				number("Height in cm.", SuggestionRules.MIN_HEIGHT_CM, SuggestionRules.MAX_HEIGHT_CM))
		.required("weightKg",
				number("Current body weight in kg.", SuggestionRules.MIN_WEIGHT_KG, SuggestionRules.MAX_WEIGHT_KG))
		.required("birthYear", integer("Year of birth, for example 1990. The age must be from " + SuggestionRules.MIN_AGE
				+ " to " + SuggestionRules.MAX_AGE + "."))
		.required("sexForFormula", constant("Sex for the formula, which knows only these two. The user chooses.", Sex.class))
		.required("activityLevel", constant("The level that fits the daily routine the user describes. " + levels(),
				ActivityLevel.class))
		.required("goal", constant("LOSE, MAINTAIN or GAIN weight.", Goal.class))
		.optional("weeklyRateKg", positiveNumber(
				"Change of weight in kg per week, as a positive number. Required for LOSE and GAIN, not allowed for MAINTAIN. At most 1 kg and 1% of the body weight for LOSE, at most 0.5% of it for GAIN."))
		.tool("suggest_targets", "Suggest targets", """
				Calculates daily targets for kcal, protein, carbs and fat of an adult from body data, routine and goal. \
				Nothing is saved, neither the suggestion nor the body data.

				All inputs come from the user. Missing ones are asked for and never guessed. The user describes the daily \
				routine, and it is matched to one of the activity levels. All calculations come from the server.

				The result contains the targets, how they were calculated, and assumptions and warnings. The suggestion is \
				shown to the user together with its assumptions and warnings. set_targets is called only after the user has \
				explicitly agreed to the values.

				Unsafe goals are rejected with the reason and the limit, which are meant for the user. The suggestion does \
				not apply during pregnancy, while breastfeeding, or with an illness or eating disorder.""",
				Hints.READ_ONLY);

	private final SuggestionService suggestions;

	SuggestTargetsTool(SuggestionService suggestions) {
		this.suggestions = suggestions;
	}

	private static String levels() {
		return Stream.of(ActivityLevel.values())
			.map((level) -> level + ": " + level.description() + ".")
			.collect(Collectors.joining(" "));
	}

	@Override
	public Tool definition() {
		return DEFINITION;
	}

	@Override
	public Object call(JsonFields fields, Credential credential) {
		SuggestionInput input = new SuggestionInput(fields.number("heightCm"), fields.number("weightKg"),
				fields.integer("birthYear"), fields.constant("sexForFormula", Sex.class),
				fields.constant("activityLevel", ActivityLevel.class), fields.constant("goal", Goal.class),
				fields.number("weeklyRateKg"));
		fields.throwIfInvalid(this.suggestions.validate(input));
		return this.suggestions.suggest(input);
	}

}
