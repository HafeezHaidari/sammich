package sammich.auth;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import sammich.common.InvalidField;
import sammich.common.JsonFields;

/** The owner sees what an app asks for, and decides. */
@RestController
@RequestMapping(path = "/api/v1/connections/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
class ConnectionController {

	private final OAuthConnections connections;

	private final OAuthAddresses addresses;

	private final JsonMapper jsonMapper;

	ConnectionController(OAuthConnections connections, OAuthAddresses addresses, JsonMapper jsonMapper) {
		this.connections = connections;
		this.addresses = addresses;
		this.jsonMapper = jsonMapper;
	}

	/**
	 * @param name chosen by the app and not proven, or null
	 * @param host where the access goes to
	 * @param thisDevice true if that is a program on the device of the browser
	 */
	record ConnectionResponse(UUID id, String name, String host, boolean thisDevice, String scope, Instant expiresAt) {
	}

	record DecisionResponse(String redirectTo) {
	}

	@GetMapping
	ConnectionResponse get(@PathVariable UUID id) {
		this.addresses.issuer();
		OAuthConnections.Request request = this.connections.get(id);
		return new ConnectionResponse(id, request.appName(), request.host(), request.isLoopback(), OAuthAddresses.SCOPE,
				request.expiresAt());
	}

	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	DecisionResponse decide(@PathVariable UUID id, InputStream body) {
		this.addresses.issuer();
		JsonFields fields = JsonFields.read(this.jsonMapper, body);
		Boolean allow = fields.bool("allow");
		fields.throwIfInvalid((allow == null) ? List.of(new InvalidField("allow", "is required")) : List.of());
		return new DecisionResponse(this.connections.decide(id, allow));
	}

}
