package sammich.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import sammich.common.NotFoundException;
import sammich.common.Texts;

/**
 * The way from the request of an app to its token: the app asks, the owner decides, and the app
 * exchanges the code. See "Connecting AI apps" in docs/ARCHITECTURE.md.
 */
@Service
class OAuthConnections {

	static final Duration REQUEST_LIFETIME = Duration.ofMinutes(10);

	static final Duration CODE_LIFETIME = Duration.ofSeconds(60);

	/** Everybody can ask, so an app only has its newest requests. */
	static final int MAX_REQUESTS_PER_APP = 10;

	private static final int MAX_LABEL_LENGTH = 100;

	private final OAuthApps apps;

	private final AccessTokenService tokens;

	private final OAuthAddresses addresses;

	private final JdbcClient jdbcClient;

	private final TransactionTemplate transaction;

	private final Clock clock;

	OAuthConnections(OAuthApps apps, AccessTokenService tokens, OAuthAddresses addresses, JdbcClient jdbcClient,
			PlatformTransactionManager transactionManager, Clock clock) {
		this.apps = apps;
		this.tokens = tokens;
		this.addresses = addresses;
		this.jdbcClient = jdbcClient;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	/** @param state null if the app has not sent one */
	record Request(UUID appId, String appName, String redirectUri, String state, String codeChallenge, String resource,
			Instant expiresAt) {

		String host() {
			return RedirectAddress.parse(this.redirectUri).host();
		}

		boolean isLoopback() {
			return RedirectAddress.parse(this.redirectUri).isLoopback();
		}

	}

	/** @param redirectUri the address of the request, which must be the same */
	record Exchange(OAuthApp app, String code, String redirectUri, String codeVerifier, String resource) {
	}

	private record Code(UUID appId, String redirectUri, String codeChallenge, String resource, Instant expiresAt,
			UUID accessTokenId) {
	}

	/** Stores a request that was already checked. Returns its ID, or nothing if the app was removed in the meantime. */
	Optional<UUID> add(OAuthApp app, String redirectUri, String state, String codeChallenge) {
		UUID id = UUID.randomUUID();
		Instant now = AccessTokenService.now(this.clock);
		// Waits if the app is just being removed. After that, it is not found. Otherwise, the lock keeps it.
		int stored = this.jdbcClient.sql("""
				INSERT INTO oauth_request (id, app_id, redirect_uri, state, code_challenge, resource, created_at,
				    expires_at)
				SELECT :id, id, :redirectUri, :state, :codeChallenge, :resource, :now, :expiresAt
				FROM oauth_app WHERE id = :appId FOR KEY SHARE""")
			.param("id", id)
			.param("appId", app.id())
			.param("redirectUri", redirectUri)
			.param("state", state, Types.VARCHAR)
			.param("codeChallenge", codeChallenge)
			.param("resource", this.addresses.resource())
			.param("now", AccessTokenService.timestamp(now))
			.param("expiresAt", AccessTokenService.timestamp(now.plus(REQUEST_LIFETIME)))
			.update();
		if (stored == 0) {
			return Optional.empty();
		}
		this.jdbcClient.sql("""
				DELETE FROM oauth_request WHERE id IN (
				    SELECT id FROM oauth_request WHERE id IN (
				        SELECT id FROM oauth_request WHERE app_id = :appId AND id <> :id
				        ORDER BY created_at DESC, id OFFSET :others)
				    FOR UPDATE SKIP LOCKED)""")
			.param("appId", app.id())
			.param("id", id)
			.param("others", MAX_REQUESTS_PER_APP - 1)
			.update();
		return Optional.of(id);
	}

	Request get(UUID id) {
		return this.jdbcClient.sql("""
				SELECT request.*, app.name FROM oauth_request request JOIN oauth_app app ON app.id = request.app_id
				WHERE request.id = :id AND request.expires_at > :now""")
			.param("id", id)
			.param("now", AccessTokenService.timestamp(AccessTokenService.now(this.clock)))
			.query(OAuthConnections::toRequest)
			.optional()
			.orElseThrow(OAuthConnections::requestNotFound);
	}

	/** Stores the decision, which ends the request, and returns the address for the browser. */
	String decide(UUID id, boolean allow) {
		return this.transaction.execute((status) -> {
			Request request = get(id);
			if (!this.apps.keep(request.appId())) {
				throw requestNotFound();
			}
			// Of two simultaneous decisions, only one deletes the row.
			if (this.jdbcClient.sql("DELETE FROM oauth_request WHERE id = :id").param("id", id).update() == 0) {
				throw requestNotFound();
			}
			return allow ? answer(request.redirectUri(), "code", createCode(request), null, request.state())
					: error(request.redirectUri(), "access_denied", "The owner has refused the access.",
							request.state());
		});
	}

	/** Returns the address that tells an app about an error. */
	String error(String redirectUri, String error, String description, String state) {
		return answer(redirectUri, "error", error, description, state);
	}

	private String answer(String redirectUri, String name, String value, String description, String state) {
		Map<String, String> parameters = new LinkedHashMap<>();
		parameters.put(name, value);
		parameters.put("error_description", description);
		parameters.put("state", state);
		parameters.put("iss", this.addresses.issuer());
		return RedirectAddress.with(redirectUri, parameters);
	}

	private String createCode(Request request) {
		String code = Secrets.random();
		this.jdbcClient.sql("""
				INSERT INTO oauth_code (code_hash, app_id, redirect_uri, code_challenge, resource, expires_at)
				VALUES (:hash, :appId, :redirectUri, :codeChallenge, :resource, :expiresAt)""")
			.param("hash", Secrets.hash(code))
			.param("appId", request.appId())
			.param("redirectUri", request.redirectUri())
			.param("codeChallenge", request.codeChallenge())
			.param("resource", request.resource())
			.param("expiresAt",
					AccessTokenService.timestamp(AccessTokenService.now(this.clock).plus(CODE_LIFETIME)))
			.update();
		return code;
	}

	/** Returns the token, or nothing if the code is not valid for this app and request. */
	Optional<CreatedToken> exchange(Exchange exchange) {
		// Nothing is thrown inside, because that would undo the revocation.
		return this.transaction.execute((status) -> {
			String hash = Secrets.hash(exchange.code());
			// If the app was removed, its codes are gone too, and the code is not found.
			this.apps.keep(exchange.app().id());
			// The lock lets a second exchange wait until the first one has stored its token.
			Optional<Code> found = this.jdbcClient.sql("SELECT * FROM oauth_code WHERE code_hash = :hash FOR UPDATE")
				.param("hash", hash)
				.query(OAuthConnections::toCode)
				.optional();
			if (found.isEmpty()) {
				return Optional.empty();
			}
			Code code = found.get();
			if (code.accessTokenId() != null) {
				// Somebody else knows the code, and it is unclear who got the token.
				this.tokens.revokeIfValid(code.accessTokenId());
				return Optional.empty();
			}
			if (!isValid(code, exchange)) {
				return Optional.empty();
			}
			CreatedToken token = this.tokens.createForApp(label(exchange.app().name(), code.redirectUri()));
			this.jdbcClient.sql("UPDATE oauth_code SET access_token_id = :tokenId WHERE code_hash = :hash")
				.param("tokenId", token.accessToken().id())
				.param("hash", hash)
				.update();
			this.jdbcClient.sql("UPDATE oauth_app SET connected_at = coalesce(connected_at, :now) WHERE id = :id")
				.param("now", AccessTokenService.timestamp(token.accessToken().createdAt()))
				.param("id", code.appId())
				.update();
			return Optional.of(token);
		});
	}

	private boolean isValid(Code code, Exchange exchange) {
		String challenge = Base64.getUrlEncoder()
			.withoutPadding()
			.encodeToString(Sha256.hash(exchange.codeVerifier()));
		return code.expiresAt().isAfter(this.clock.instant()) && code.appId().equals(exchange.app().id())
				&& code.redirectUri().equals(exchange.redirectUri()) && code.resource().equals(exchange.resource())
				&& MessageDigest.isEqual(challenge.getBytes(StandardCharsets.US_ASCII),
						code.codeChallenge().getBytes(StandardCharsets.US_ASCII));
	}

	/** The host is more important than the name, which everybody can choose, so only the name is shortened. */
	static String label(String name, String redirectUri) {
		String host = RedirectAddress.parse(redirectUri).host();
		if (host.length() > MAX_LABEL_LENGTH) {
			// The end of a host tells whom it belongs to.
			return "…" + host.substring(host.length() - MAX_LABEL_LENGTH + 1);
		}
		int space = MAX_LABEL_LENGTH - host.length() - " ()".length();
		if (name == null || space < 2) {
			return host;
		}
		String shortName = (Texts.length(name) <= space) ? name
				: name.substring(0, name.offsetByCodePoints(0, space - 1)) + "…";
		return shortName + " (" + host + ")";
	}

	private static NotFoundException requestNotFound() {
		return new NotFoundException("This request does not exist or has expired. Start again in the app.");
	}

	private static Request toRequest(ResultSet row, int rowNumber) throws SQLException {
		return new Request(row.getObject("app_id", UUID.class), row.getString("name"), row.getString("redirect_uri"),
				row.getString("state"), row.getString("code_challenge"), row.getString("resource"),
				row.getObject("expires_at", OffsetDateTime.class).toInstant());
	}

	private static Code toCode(ResultSet row, int rowNumber) throws SQLException {
		return new Code(row.getObject("app_id", UUID.class), row.getString("redirect_uri"),
				row.getString("code_challenge"), row.getString("resource"),
				row.getObject("expires_at", OffsetDateTime.class).toInstant(),
				row.getObject("access_token_id", UUID.class));
	}

}
