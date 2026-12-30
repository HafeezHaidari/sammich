package sammich.meal;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import sammich.common.InvalidField;
import sammich.common.ValidationException;

/** Takes dates as text, because Spring would accept other formats and stop at the first error. */
@RestController
@RequestMapping(path = "/api/v1", produces = MediaType.APPLICATION_JSON_VALUE)
class DayController {

	private final DayService days;

	DayController(DayService days) {
		this.days = days;
	}

	record RangeResponse(List<DaySummary> days) {
	}

	@GetMapping("/summary/today")
	DaySummary today() {
		return this.days.today();
	}

	@GetMapping("/days/{date}")
	Day day(@PathVariable String date) {
		List<InvalidField> errors = new ArrayList<>();
		LocalDate day = parse("date", date, errors);
		throwIfInvalid(errors);
		return this.days.day(day);
	}

	@GetMapping("/days")
	RangeResponse range(@RequestParam(required = false) String from, @RequestParam(required = false) String to) {
		List<InvalidField> errors = new ArrayList<>();
		LocalDate first = parse("from", from, errors);
		LocalDate last = parse("to", to, errors);
		throwIfInvalid(errors);
		return new RangeResponse(this.days.range(first, last));
	}

	/** Returns null if the text is missing or not a date. Only the second is an error here. */
	private static LocalDate parse(String field, String text, List<InvalidField> errors) {
		if (text == null) {
			return null;
		}
		try {
			return LocalDate.parse(text);
		}
		catch (DateTimeParseException ex) {
			errors.add(new InvalidField(field, "must be a valid date in the format 2026-12-29"));
			return null;
		}
	}

	private static void throwIfInvalid(List<InvalidField> errors) {
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
	}

}
