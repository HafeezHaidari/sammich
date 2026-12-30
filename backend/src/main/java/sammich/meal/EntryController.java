package sammich.meal;

import java.io.InputStream;
import java.util.List;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import sammich.common.InvalidField;
import sammich.common.JsonFields;

@RestController
@RequestMapping(path = "/api/v1/entries/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
class EntryController {

	private final EntryService entries;

	private final JsonMapper jsonMapper;

	EntryController(EntryService entries, JsonMapper jsonMapper) {
		this.entries = entries;
		this.jsonMapper = jsonMapper;
	}

	@PatchMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	EditResult edit(@PathVariable UUID id, InputStream body) {
		return this.entries.edit(id, readInput(body));
	}

	@DeleteMapping
	DeleteResult delete(@PathVariable UUID id) {
		return this.entries.delete(id);
	}

	private EntryInput readInput(InputStream body) {
		JsonFields fields = JsonFields.read(this.jsonMapper, body);
		EntryInput input = readFields(fields);
		fields.throwIfInvalid(validate(this.entries, fields, input));
		return input;
	}

	/** @param fields from which nothing else was read before */
	static List<InvalidField> validate(EntryService entries, JsonFields fields, EntryInput input) {
		// If the only field has a wrong type, the input is empty, but the client did send something.
		boolean onlyUnreadable = input.isEmpty() && fields.hasUnreadableFields();
		return onlyUnreadable ? List.of() : entries.validate(input);
	}

	static EntryInput readFields(JsonFields fields) {
		JsonFields estimate = fields.object("estimate");
		return new EntryInput(fields.number("amount"), fields.constant("unit", Unit.class), fields.text("eatenAt"),
				(estimate != null) ? MealController.readEstimate(estimate) : null);
	}

}
