package sammich.targets;

import java.util.List;

import org.springframework.stereotype.Service;

import sammich.common.DayCalendar;
import sammich.common.InvalidField;

/** Suggests targets from body data. Stores nothing. */
@Service
public class SuggestionService {

	private final DayCalendar calendar;

	SuggestionService(DayCalendar calendar) {
		this.calendar = calendar;
	}

	/** Returns every error of the input. A valid input can still have a result that is too low. */
	public List<InvalidField> validate(SuggestionInput input) {
		return SuggestionRules.validate(input, this.calendar.today().getYear());
	}

	public Suggestion suggest(SuggestionInput input) {
		return SuggestionRules.suggest(input, this.calendar.today().getYear());
	}

}
