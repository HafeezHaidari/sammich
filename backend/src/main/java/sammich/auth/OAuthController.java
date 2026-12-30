package sammich.auth;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.core.exc.JacksonIOException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import sammich.common.InvalidField;
import sammich.common.RateLimitedException;
import sammich.common.Texts;
import sammich.common.ValidationException;

/**
 * OAuth for AI apps, see "Connecting AI apps" in docs/ARCHITECTURE.md. Nobody is logged in here, so
 * everything in a request may come from an attacker. Without a public address, every path is unknown.
 */
@RestController
class OAuthController {

	private static final int MAX_REDIRECT_URIS = 10;

	private static final int MAX_NAME_LENGTH = 100;

	private static final String CODE_GRANT = "authorization_code";

	private static final List<String> AUTH_METHODS = List.of("none", "client_secret_post", "client_secret_basic");

	/** The first two decide whether anything may be sent back to the app. */
	private static final List<String> TARGET_PARAMETERS = List.of("client_id", "redirect_uri");

	private static final List<String> AUTHORIZE_PARAMETERS = List.of("response_type", "state", "code_challenge",
			"code_challenge_method", "resource", "scope");

	private static final List<String> TOKEN_PARAMETERS = List.of("grant_type", "code", "redirect_uri", "client_id",
			"client_secret", "code_verifier", "resource");

	/** SHA-256 in Base64 URL format. */
	private static final Pattern CODE_CHALLENGE = Pattern.compile("[A-Za-z0-9_-]{43}");

	private static final Pattern CODE_VERIFIER = Pattern.compile("[A-Za-z0-9._~-]{43,128}");

	private static final Pattern BASIC = Pattern.compile("Basic +(\\S+)", Pattern.CASE_INSENSITIVE);

	private final OAuthAddresses addresses;

	private final OAuthApps apps;

	private final OAuthConnections connections;

	private final RateLimiter rateLimiter;

	private final ClientAddress clientAddress;

	private final JsonMapper jsonMapper;

	OAuthController(OAuthAddresses addresses, OAuthApps apps, OAuthConnections connections, RateLimiter rateLimiter,
			ClientAddress clientAddress, JsonMapper jsonMapper) {
		this.addresses = addresses;
		this.apps = apps;
		this.connections = connections;
		this.rateLimiter = rateLimiter;
		this.clientAddress = clientAddress;
		this.jsonMapper = jsonMapper;
	}

	/** RFC 9728. */
	@GetMapping({ "/.well-known/oauth-protected-resource", OAuthAddresses.RESOURCE_METADATA_PATH })
	Map<String, Object> resourceMetadata() {
		Map<String, Object> metadata = new LinkedHashMap<>();
		metadata.put("resource", this.addresses.resource());
		metadata.put("authorization_servers", List.of(this.addresses.issuer()));
		metadata.put("scopes_supported", List.of(OAuthAddresses.SCOPE));
		metadata.put("bearer_methods_supported", List.of("header"));
		metadata.put("resource_name", "Sammich");
		return metadata;
	}

	/** RFC 8414. Contains exactly what works. */
	@GetMapping("/.well-known/oauth-authorization-server")
	Map<String, Object> serverMetadata() {
		String issuer = this.addresses.issuer();
		Map<String, Object> metadata = new LinkedHashMap<>();
		metadata.put("issuer", issuer);
		metadata.put("authorization_endpoint", issuer + "/oauth/authorize");
		metadata.put("token_endpoint", issuer + "/oauth/token");
		metadata.put("registration_endpoint", issuer + "/oauth/register");
		metadata.put("scopes_supported", List.of(OAuthAddresses.SCOPE));
		metadata.put("response_types_supported", List.of("code"));
		metadata.put("response_modes_supported", List.of("query"));
		metadata.put("grant_types_supported", List.of(CODE_GRANT));
		metadata.put("token_endpoint_auth_methods_supported", AUTH_METHODS);
		metadata.put("code_challenge_methods_supported", List.of("S256"));
		metadata.put("authorization_response_iss_parameter_supported", true);
		return metadata;
	}

	/** RFC 7591. Unknown fields are ignored, and the answer tells what was registered. */
	@PostMapping("/oauth/register")
	ResponseEntity<Map<String, Object>> register(InputStream body, HttpServletRequest request) {
		this.addresses.issuer();
		if (!isType(request, MediaType.APPLICATION_JSON)) {
			throw invalidMetadata("The request body must be sent as JSON.");
		}
		JsonNode metadata = readObject(body);
		List<String> redirectUris = redirectUris(metadata);
		String name = name(metadata.get("client_name"));
		requireSupported(metadata, "grant_types", CODE_GRANT);
		requireSupported(metadata, "response_types", "code");
		String authMethod = authMethod(metadata.get("token_endpoint_auth_method"));
		OAuthApps.Registered registered = this.apps.register(this.clientAddress.of(request), name, redirectUris,
				!authMethod.equals("none"));

		Map<String, Object> response = new LinkedHashMap<>();
		response.put("client_id", registered.app().id());
		response.put("client_id_issued_at", registered.createdAt().getEpochSecond());
		if (registered.secret() != null) {
			response.put("client_secret", registered.secret());
			// The secret does not expire.
			response.put("client_secret_expires_at", 0);
		}
		if (name != null) {
			response.put("client_name", name);
		}
		response.put("redirect_uris", redirectUris);
		response.put("grant_types", List.of(CODE_GRANT));
		response.put("response_types", List.of("code"));
		response.put("token_endpoint_auth_method", authMethod);
		response.put("scope", OAuthAddresses.SCOPE);
		return ResponseEntity.status(HttpStatus.CREATED).cacheControl(noStore()).body(response);
	}

	private JsonNode readObject(InputStream body) {
		JsonNode node = null;
		try {
			node = this.jsonMapper.readerFor(JsonNode.class)
				.with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
				.readValue(body);
		}
		catch (JacksonIOException ex) {
			throw ex;
		}
		catch (JacksonException ex) {
			// Reported below. The message quotes the body.
		}
		if (node == null || !node.isObject()) {
			throw invalidMetadata("The request body must be a JSON object.");
		}
		return node;
	}

	private static List<String> redirectUris(JsonNode metadata) {
		JsonNode addresses = metadata.get("redirect_uris");
		if (addresses == null || !addresses.isArray() || addresses.isEmpty() || addresses.size() > MAX_REDIRECT_URIS) {
			throw new OAuthException(400, "invalid_redirect_uri",
					"redirect_uris must have 1 to " + MAX_REDIRECT_URIS + " addresses.");
		}
		List<String> result = new ArrayList<>();
		for (JsonNode address : addresses.values()) {
			if (!address.isString() || RedirectAddress.parse(address.stringValue()) == null) {
				throw new OAuthException(400, "invalid_redirect_uri",
						"Every address must start with https://, or with http:// and localhost, 127.0.0.1 or [::1]."
								+ " A user name, a fragment and special characters are not allowed.");
			}
			result.add(address.stringValue());
		}
		return result;
	}

	/** HTML is only text here. Invisible characters are refused, because they can make a name look like another one. */
	private static String name(JsonNode value) {
		if (value == null || value.isNull()) {
			return null;
		}
		String name = value.isString() ? Texts.trim(value.stringValue()) : "";
		if (name.isEmpty() || Texts.length(name) > MAX_NAME_LENGTH || !name.codePoints().allMatch(OAuthController::isVisible)) {
			throw invalidMetadata("client_name must have 1 to " + MAX_NAME_LENGTH + " visible characters.");
		}
		return name;
	}

	private static boolean isVisible(int character) {
		return switch (Character.getType(character)) {
			case Character.CONTROL, Character.FORMAT, Character.SURROGATE, Character.PRIVATE_USE, Character.UNASSIGNED,
					Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR ->
				false;
			default -> true;
		};
	}

	/** An app may also name what does not exist here, such as refresh tokens. It gets only what does. */
	private static void requireSupported(JsonNode metadata, String field, String supported) {
		JsonNode values = metadata.get(field);
		if (values == null || values.isNull()) {
			return;
		}
		if (values.isArray()) {
			for (JsonNode value : values.values()) {
				if (value.isString() && value.stringValue().equals(supported)) {
					return;
				}
			}
		}
		throw invalidMetadata(field + " must contain " + supported + ".");
	}

	/** Without the field, the standard demands client_secret_basic. */
	private static String authMethod(JsonNode value) {
		if (value == null || value.isNull()) {
			return "client_secret_basic";
		}
		if (!value.isString() || !AUTH_METHODS.contains(value.stringValue())) {
			throw invalidMetadata("token_endpoint_auth_method must be one of " + String.join(", ", AUTH_METHODS) + ".");
		}
		return value.stringValue();
	}

	private static OAuthException invalidMetadata(String description) {
		return new OAuthException(400, "invalid_client_metadata", description);
	}

	/** Until the app and its address are known to be right, errors stay here and nobody is redirected. */
	@GetMapping("/oauth/authorize")
	ResponseEntity<Void> authorize(HttpServletRequest request) {
		String issuer = this.addresses.issuer();
		OAuthParameters target = OAuthParameters.ofQuery(request, TARGET_PARAMETERS);
		OAuthApp app = this.apps.findAfterCleaningUp(target.get("client_id"))
			.orElseThrow(OAuthController::unknownApp);
		String redirectUri = target.get("redirect_uri");
		RedirectAddress address = (redirectUri != null) ? RedirectAddress.parse(redirectUri) : null;
		if (address == null || !app.mayUse(address)) {
			throw new ValidationException(
					List.of(new InvalidField("redirect_uri", "is not an address that the app has registered")));
		}

		OAuthParameters parameters = OAuthParameters.ofQuery(request, AUTHORIZE_PARAMETERS);
		String state = parameters.get("state");
		String location;
		try {
			check(parameters);
			UUID id = this.connections.add(app, redirectUri, state, parameters.get("code_challenge"))
				.orElseThrow(OAuthController::unknownApp);
			location = issuer + "/connect?request=" + id;
		}
		catch (OAuthException ex) {
			location = this.connections.error(redirectUri, ex.getError(), ex.getMessage(), state);
		}
		return ResponseEntity.status(HttpStatus.FOUND)
			.location(URI.create(location))
			.cacheControl(noStore())
			.header("Referrer-Policy", "no-referrer")
			.build();
	}

	private static ValidationException unknownApp() {
		return new ValidationException(List.of(new InvalidField("client_id",
				"is not a registered app. Remove the connection in the app and add it again.")));
	}

	/** The scope is not checked: there is only one, the owner agrees to it, and the answer to the app names it. */
	private void check(OAuthParameters parameters) {
		if (parameters.hasRepeated(AUTHORIZE_PARAMETERS)) {
			throw invalidRequest("A parameter was sent more than once.");
		}
		String state = parameters.get("state");
		if (state != null && !Texts.isStorable(state)) {
			throw invalidRequest("state contains invalid characters.");
		}
		String responseType = parameters.get("response_type");
		if (responseType == null) {
			throw invalidRequest("response_type is required.");
		}
		if (!responseType.equals("code")) {
			throw new OAuthException(400, "unsupported_response_type", "response_type must be code.");
		}
		String challenge = parameters.get("code_challenge");
		// Without a method, the standard assumes "plain".
		if (challenge == null || !CODE_CHALLENGE.matcher(challenge).matches()
				|| !"S256".equals(parameters.get("code_challenge_method"))) {
			throw invalidRequest("A code_challenge with the code_challenge_method S256 is required.");
		}
		resource(parameters);
	}

	/** Not all apps name the resource. There is only one, so nothing is unclear without it. */
	private String resource(OAuthParameters parameters) {
		String resource = parameters.get("resource");
		if (resource != null && !resource.equals(this.addresses.resource())) {
			throw new OAuthException(400, "invalid_target", "The resource must be the address of this MCP server.");
		}
		return this.addresses.resource();
	}

	private static OAuthException invalidRequest(String description) {
		return new OAuthException(400, "invalid_request", description);
	}

	/** A wrong secret or code counts as a failed attempt. A blocked address can still use a right one. */
	@PostMapping("/oauth/token")
	ResponseEntity<Map<String, Object>> token(InputStream body, HttpServletRequest request,
			@RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization)
			throws IOException {
		this.addresses.issuer();
		OAuthParameters parameters = readForm(body, request);
		String grantType = parameters.get("grant_type");
		if (grantType == null) {
			throw invalidRequest("grant_type is required.");
		}
		if (!grantType.equals(CODE_GRANT)) {
			throw new OAuthException(400, "unsupported_grant_type", "grant_type must be " + CODE_GRANT + ".");
		}
		String code = parameters.get("code");
		String redirectUri = parameters.get("redirect_uri");
		String verifier = parameters.get("code_verifier");
		if (code == null || redirectUri == null || verifier == null || !CODE_VERIFIER.matcher(verifier).matches()) {
			throw invalidRequest("code, redirect_uri and a code_verifier of 43 to 128 characters are required.");
		}
		String resource = resource(parameters);
		OAuthApp app = authenticate(parameters, authorization, request);
		CreatedToken token = this.connections
			.exchange(new OAuthConnections.Exchange(app, code, redirectUri, verifier, resource))
			.orElseThrow(() -> failed(request, new OAuthException(400, "invalid_grant",
					"The code is wrong, expired or used, or belongs to another request.")));

		Map<String, Object> response = new LinkedHashMap<>();
		response.put("access_token", token.token());
		response.put("token_type", "Bearer");
		response.put("expires_in", AccessTokenService.APP_DURATION.toSeconds());
		response.put("scope", OAuthAddresses.SCOPE);
		return ResponseEntity.ok().cacheControl(noStore()).body(response);
	}

	private static OAuthParameters readForm(InputStream body, HttpServletRequest request) throws IOException {
		if (!isType(request, MediaType.APPLICATION_FORM_URLENCODED)) {
			throw invalidRequest("The request body must be sent as a form.");
		}
		OAuthParameters parameters;
		try {
			parameters = OAuthParameters.ofForm(body);
		}
		catch (IllegalArgumentException ex) {
			throw invalidRequest("The form is not valid.");
		}
		if (parameters.hasRepeated(TOKEN_PARAMETERS)) {
			throw invalidRequest("A parameter was sent more than once.");
		}
		return parameters;
	}

	private OAuthApp authenticate(OAuthParameters parameters, String authorization, HttpServletRequest request) {
		String clientId = parameters.get("client_id");
		String secret = parameters.get("client_secret");
		if (authorization != null) {
			String[] credentials = basic(authorization);
			if (credentials.length != 2 || secret != null || clientId != null && !clientId.equals(credentials[0])) {
				throw invalidRequest("The app must send its ID and its secret in exactly one way.");
			}
			clientId = credentials[0];
			secret = credentials[1];
		}
		if (clientId == null) {
			throw invalidRequest("client_id is required.");
		}
		return this.apps.authenticate(clientId, secret)
			.orElseThrow(() -> failed(request,
					new OAuthException(401, "invalid_client", "The app is not registered, or its secret is wrong.")));
	}

	/** Returns the ID and the secret, or an empty array if the header has another format. */
	private static String[] basic(String authorization) {
		Matcher matcher = BASIC.matcher(authorization);
		if (matcher.matches()) {
			try {
				String[] parts = new String(Base64.getDecoder().decode(matcher.group(1)), StandardCharsets.UTF_8)
					.split(":", 2);
				if (parts.length == 2) {
					return new String[] { OAuthParameters.decode(parts[0]), OAuthParameters.decode(parts[1]) };
				}
			}
			catch (IllegalArgumentException ex) {
				// Not Base64, or not encoded as the standard demands.
			}
		}
		return new String[0];
	}

	/** Counts the failure. Returns the exception, or another one if the address is blocked. */
	private OAuthException failed(HttpServletRequest request, OAuthException ex) {
		try {
			this.rateLimiter.countFailure(this.clientAddress.of(request));
			return ex;
		}
		catch (RateLimitedException limited) {
			return new OAuthException(429, "temporarily_unavailable", "Too many failed attempts. Try again later.",
					limited.getRetryAfterSeconds());
		}
	}

	private static boolean isType(HttpServletRequest request, MediaType expected) {
		try {
			return request.getContentType() != null
					&& MediaType.parseMediaType(request.getContentType()).equalsTypeAndSubtype(expected);
		}
		catch (IllegalArgumentException ex) {
			return false;
		}
	}

	/** Apps do not understand the error format of the API. */
	@ExceptionHandler
	ResponseEntity<Map<String, String>> handle(OAuthException ex) {
		Map<String, String> error = new LinkedHashMap<>();
		error.put("error", ex.getError());
		error.put("error_description", ex.getMessage());
		HttpHeaders headers = new HttpHeaders();
		if (ex.getStatus() == 401) {
			// HTTP requires this header, and the standard this scheme.
			headers.set(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"sammich\"");
		}
		if (ex.getRetryAfterSeconds() != null) {
			headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()));
		}
		return ResponseEntity.status(ex.getStatus())
			.headers(headers)
			.cacheControl(noStore())
			.contentType(MediaType.APPLICATION_JSON)
			.body(error);
	}

	private static CacheControl noStore() {
		return CacheControl.noStore();
	}

}
