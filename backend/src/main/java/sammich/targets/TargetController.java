package sammich.targets;

import java.io.InputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import sammich.common.Dates;
import sammich.common.InvalidField;
import sammich.common.JsonFields;
import sammich.common.ValidationException;

@RestController
@RequestMapping(path = "/api/v1/targets", produces = MediaType.APPLICATION_JSON_VALUE)
class TargetController {

	private final TargetService targets;

	private final JsonMapper jsonMapper;

	TargetController(TargetService targets, JsonMapper jsonMapper) {
		this.targets = targets;
		this.jsonMapper = jsonMapper;
	}

	@GetMapping
	Targets get() {
		return this.targets.current();
	}

	@PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	SavedTargets replace(InputStream body) {
		JsonFields fields = JsonFields.read(this.jsonMapper, body);
		TargetsInput input = readFields(fields);
		fields.throwIfInvalid(this.targets.validate(input));
		return this.targets.replace(input);
	}

	@GetMapping("/history")
	TargetHistory history() {
		return this.targets.history();
	}

	/** Takes the date as text, because Spring would accept other formats. */
	@DeleteMapping("/{date}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable String date) {
		List<InvalidField> errors = new ArrayList<>();
		LocalDate effectiveFrom = Dates.parse("date", date, errors);
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
		this.targets.deleteUpcoming(effectiveFrom);
	}

	static TargetsInput readFields(JsonFields fields) {
		return new TargetsInput(fields.text("effectiveFrom"), fields.number("kcal"), fields.number("protein"),
				fields.number("carbs"), fields.number("fat"));
	}

}
