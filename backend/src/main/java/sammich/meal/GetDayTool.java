package sammich.meal;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.springframework.stereotype.Component;

import sammich.auth.Credential;
import sammich.common.Dates;
import sammich.common.DayCalendar;
import sammich.common.InvalidField;
import sammich.common.JsonFields;
import sammich.mcp.Hints;
import sammich.mcp.InputSchema;
import sammich.mcp.McpTool;

import static sammich.mcp.InputSchema.text;

@Component
class GetDayTool implements McpTool {

	private static final Tool DEFINITION = InputSchema.object()
		.optional("date", text(
				"Day in the format 2026-12-29, from 2000-01-01 to 2099-12-31. Omitted for today in the user's timezone.",
				"date"))
		.tool("get_day", "Get day", """
				Returns everything logged on a day, with the ID of each entry, and the totals of the day.

				For kcal, protein, carbs and fat it contains the consumed value, the target, what remains and the percentage \
				reached. A negative remaining value means that the target is exceeded. Values of a target that is not set \
				are null, and targetsSet is false if there is none for that day. estimatedCount is the number of entries with estimated values.""",
				Hints.READ_ONLY);

	private final DayService days;

	private final DayCalendar calendar;

	GetDayTool(DayService days, DayCalendar calendar) {
		this.days = days;
		this.calendar = calendar;
	}

	@Override
	public Tool definition() {
		return DEFINITION;
	}

	@Override
	public Object call(JsonFields fields, Credential credential) {
		List<InvalidField> errors = new ArrayList<>();
		LocalDate date = Dates.parse("date", fields.text("date"), errors);
		fields.throwIfInvalid(errors);
		return this.days.day((date != null) ? date : this.calendar.today());
	}

}
