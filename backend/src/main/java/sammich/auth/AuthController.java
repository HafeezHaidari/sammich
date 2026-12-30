package sammich.auth;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import sammich.common.ApiException;
import sammich.common.ErrorCode;
import sammich.common.InvalidField;
import sammich.common.JsonFields;

@RestController
@RequestMapping(path = "/api/v1/auth", produces = MediaType.APPLICATION_JSON_VALUE)
class AuthController {

	private final AccessTokenService tokens;

	private final OwnerPassword ownerPassword;

	private final RateLimiter rateLimiter;

	private final ClientAddress clientAddress;

	private final JsonMapper jsonMapper;

	AuthController(AccessTokenService tokens, OwnerPassword ownerPassword, RateLimiter rateLimiter,
			ClientAddress clientAddress, JsonMapper jsonMapper) {
		this.tokens = tokens;
		this.ownerPassword = ownerPassword;
		this.rateLimiter = rateLimiter;
		this.clientAddress = clientAddress;
		this.jsonMapper = jsonMapper;
	}

	record LoginResponse(Instant expiresAt) {
	}

	/** {@link CredentialFilter} already rejected blocked addresses, but others may fail in the meantime. */
	@PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
	ResponseEntity<LoginResponse> login(InputStream body, HttpServletRequest request) {
		JsonFields fields = JsonFields.read(this.jsonMapper, body);
		String password = fields.text("password");
		fields.throwIfInvalid(
				(password == null) ? List.of(new InvalidField("password", "is required")) : List.of());
		if (!this.rateLimiter.attempt(this.clientAddress.of(request), () -> this.ownerPassword.matches(password))) {
			throw new ApiException(ErrorCode.UNAUTHORIZED, "The password is wrong.", Map.of());
		}
		CreatedToken session = this.tokens.login(password).orElseThrow();
		return ResponseEntity.ok()
			.header(HttpHeaders.SET_COOKIE, SessionCookie.of(session.token()))
			.body(new LoginResponse(session.accessToken().expiresAt()));
	}

	@PostMapping("/logout")
	ResponseEntity<Void> logout(@AuthenticationPrincipal Credential session) {
		this.tokens.revoke(session.id());
		return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, SessionCookie.removal()).build();
	}

}
