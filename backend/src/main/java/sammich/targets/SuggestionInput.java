package sammich.targets;

import java.math.BigDecimal;

/** Body data of an adult. It is never stored or logged, see "Suggested targets" in docs/ARCHITECTURE.md. */
public record SuggestionInput(BigDecimal heightCm, BigDecimal weightKg, Integer birthYear,
		SuggestionRules.Sex sexForFormula, SuggestionRules.ActivityLevel activityLevel, SuggestionRules.Goal goal,
		BigDecimal weeklyRateKg) {

	/** Leaves the values out, so that they cannot reach a log by accident. */
	@Override
	public String toString() {
		return "SuggestionInput[...]";
	}

}
