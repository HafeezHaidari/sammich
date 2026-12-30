package sammich.meal;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import sammich.auth.Credential;
import sammich.common.ApiException;
import sammich.common.ErrorCode;
import sammich.common.InvalidField;
import sammich.common.JsonFields;

@RestController
@RequestMapping(path = "/api/v1/meals", produces = MediaType.APPLICATION_JSON_VALUE)
class MealController {

	private final MealService meals;

	private final JsonMapper jsonMapper;

	MealController(MealService meals, JsonMapper jsonMapper) {
		this.meals = meals;
		this.jsonMapper = jsonMapper;
	}

	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	ResponseEntity<LogResult.Logged> log(InputStream body, @AuthenticationPrincipal Credential credential) {
		LogResult.Logged logged = loggedOrThrow(this.meals.log(readInput(body), credential.id()));
		return ResponseEntity.status(logged.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(logged);
	}

	static LogResult.Logged loggedOrThrow(LogResult result) {
		return switch (result) {
			case LogResult.Logged logged -> logged;
			case LogResult.KeyConflict conflict -> throw new ApiException(ErrorCode.IDEMPOTENCY_CONFLICT,
					"This idempotency key was already used for a different meal.", Map.of());
		};
	}

	private MealInput readInput(InputStream body) {
		JsonFields fields = JsonFields.read(this.jsonMapper, body);
		MealInput input = readFields(fields);
		List<InvalidField> errors = new ArrayList<>();
		// Only REST requires the key.
		if (input.idempotencyKey() == null) {
			errors.add(new InvalidField("idempotencyKey", "is required"));
		}
		errors.addAll(this.meals.validate(input));
		fields.throwIfInvalid(errors);
		return input;
	}

	static MealInput readFields(JsonFields fields) {
		List<JsonFields> items = fields.objects("items");
		return new MealInput(fields.text("idempotencyKey"), fields.text("eatenAt"),
				(items != null) ? items.stream().map(MealController::readItem).toList() : null);
	}

	private static ItemInput readItem(JsonFields item) {
		JsonFields estimate = item.object("estimate");
		return new ItemInput(item.uuid("productId"), item.number("amount"), item.constant("unit", Unit.class),
				(estimate != null) ? readEstimate(estimate) : null);
	}

	static EstimateInput readEstimate(JsonFields estimate) {
		return new EstimateInput(estimate.text("description"), estimate.number("kcal"), estimate.number("protein"),
				estimate.number("carbs"), estimate.number("fat"));
	}

}
