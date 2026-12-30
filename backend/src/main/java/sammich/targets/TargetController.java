package sammich.targets;

import java.io.InputStream;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import sammich.common.JsonFields;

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
	Targets replace(InputStream body) {
		JsonFields fields = JsonFields.read(this.jsonMapper, body);
		TargetsInput input = readFields(fields);
		fields.throwIfInvalid(this.targets.validate(input));
		return this.targets.replace(input);
	}

	static TargetsInput readFields(JsonFields fields) {
		return new TargetsInput(fields.number("kcal"), fields.number("protein"), fields.number("carbs"),
				fields.number("fat"));
	}

}
