package sammich.auth;

import java.io.InputStream;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import sammich.common.JsonFields;

@RestController
@RequestMapping(path = "/api/v1/tokens", produces = MediaType.APPLICATION_JSON_VALUE)
class TokenController {

	private final AccessTokenService tokens;

	private final JsonMapper jsonMapper;

	TokenController(AccessTokenService tokens, JsonMapper jsonMapper) {
		this.tokens = tokens;
		this.jsonMapper = jsonMapper;
	}

	record ListResponse(List<AccessToken> tokens) {
	}

	@GetMapping
	ListResponse list() {
		return new ListResponse(this.tokens.list());
	}

	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	CreatedToken create(InputStream body) {
		JsonFields fields = JsonFields.read(this.jsonMapper, body);
		TokenInput input = new TokenInput(
				fields.constant("kind", EnumSet.complementOf(EnumSet.of(TokenKind.SESSION))), fields.text("label"));
		fields.throwIfInvalid(this.tokens.validate(input));
		return this.tokens.create(input);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void revoke(@PathVariable UUID id) {
		this.tokens.revoke(id);
	}

}
