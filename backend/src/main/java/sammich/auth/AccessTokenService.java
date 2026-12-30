package sammich.auth;

import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import sammich.common.InvalidField;
import sammich.common.NotFoundException;
import sammich.common.Texts;
import sammich.common.ValidationException;

/** Creates, checks and revokes access tokens and sessions. Only their hashes are stored. */
@Service
class AccessTokenService {

	static final Duration SESSION_DURATION = Duration.ofDays(180);

	private static final Logger logger = LoggerFactory.getLogger(AccessTokenService.class);

	private static final Duration LAST_USED_INTERVAL = Duration.ofMinutes(5);

	private static final int MAX_LABEL_LENGTH = 100;

	private static final int RANDOM_BYTES = 32;

	private static final String PREFIX = "sammich_";

	private static final Pattern FORMAT = Pattern.compile(PREFIX + "[A-Za-z0-9_-]{43}");

	private static final String VALID = "revoked_at IS NULL AND (expires_at IS NULL OR expires_at > :now)";

	private final SecureRandom random = new SecureRandom();

	private final OwnerPassword ownerPassword;

	private final JdbcClient jdbcClient;

	private final Clock clock;

	AccessTokenService(OwnerPassword ownerPassword, JdbcClient jdbcClient, Clock clock) {
		this.ownerPassword = ownerPassword;
		this.jdbcClient = jdbcClient;
		this.clock = clock;
	}

	/** Returns every error of the input. Creating checks again, so calling this first is optional. */
	List<InvalidField> validate(TokenInput input) {
		List<InvalidField> errors = new ArrayList<>();
		if (input.kind() == null) {
			errors.add(new InvalidField("kind", "is required"));
		}
		else if (input.kind() == TokenKind.SESSION) {
			errors.add(new InvalidField("kind", "must not be SESSION"));
		}
		String label = Texts.trim(input.label());
		if (label == null || label.isEmpty()) {
			errors.add(new InvalidField("label", "is required"));
		}
		else {
			if (Texts.length(label) > MAX_LABEL_LENGTH) {
				errors.add(new InvalidField("label", "must have at most " + MAX_LABEL_LENGTH + " characters"));
			}
			if (!Texts.isStorable(label)) {
				errors.add(new InvalidField("label", "contains invalid characters"));
			}
		}
		return errors;
	}

	CreatedToken create(TokenInput input) {
		List<InvalidField> errors = validate(input);
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
		return insert(input.kind(), Texts.trim(input.label()), now(), null);
	}

	/** Starts a session, or returns nothing if the password is wrong. */
	Optional<CreatedToken> login(String password) {
		if (!this.ownerPassword.matches(password)) {
			return Optional.empty();
		}
		Instant now = now();
		return Optional.of(insert(TokenKind.SESSION, "Dashboard", now, now.plus(SESSION_DURATION)));
	}

	/** Returns the valid tokens and sessions, newest first. */
	List<AccessToken> list() {
		return this.jdbcClient.sql("""
				SELECT id, kind, label, created_at, last_used_at, expires_at FROM access_token
				WHERE %s
				ORDER BY created_at DESC, id""".formatted(VALID))
			.param("now", timestamp(now()))
			.query(AccessTokenService::toAccessToken)
			.list();
	}

	void revoke(UUID id) {
		int revoked = this.jdbcClient.sql("UPDATE access_token SET revoked_at = :now WHERE id = :id AND " + VALID)
			.param("now", timestamp(now()))
			.param("id", id)
			.update();
		if (revoked == 0) {
			throw new NotFoundException("Token not found.");
		}
	}

	/**
	 * Returns the credential with this value, or nothing if it is not valid. The database compares
	 * hashes, so response times say nothing about how similar a guess is to a real token.
	 */
	Optional<Credential> authenticate(String token) {
		if (!FORMAT.matcher(token).matches()) {
			return Optional.empty();
		}
		Instant now = now();
		Optional<AccessToken> found = this.jdbcClient.sql("""
				SELECT id, kind, label, created_at, last_used_at, expires_at FROM access_token
				WHERE token_hash = :hash AND %s""".formatted(VALID))
			.param("hash", hash(token))
			.param("now", timestamp(now))
			.query(AccessTokenService::toAccessToken)
			.optional();
		found.ifPresent((accessToken) -> updateLastUsed(accessToken, now));
		return found.map((accessToken) -> new Credential(accessToken.id(), accessToken.kind()));
	}

	/** The statement checks the time again, because simultaneous requests read the same old value. */
	private void updateLastUsed(AccessToken accessToken, Instant now) {
		Instant limit = now.minus(LAST_USED_INTERVAL);
		if (accessToken.lastUsedAt() != null && accessToken.lastUsedAt().isAfter(limit)) {
			return;
		}
		try {
			this.jdbcClient.sql("""
					UPDATE access_token SET last_used_at = :now
					WHERE id = :id AND (last_used_at IS NULL OR last_used_at <= :limit)""")
				.param("now", timestamp(now))
				.param("id", accessToken.id())
				.param("limit", timestamp(limit))
				.update();
		}
		catch (RuntimeException ex) {
			logger.warn("Could not store the last use of an access token: {}", ex.getClass().getName());
		}
	}

	private CreatedToken insert(TokenKind kind, String label, Instant createdAt, Instant expiresAt) {
		byte[] bytes = new byte[RANDOM_BYTES];
		this.random.nextBytes(bytes);
		String token = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		AccessToken accessToken = new AccessToken(UUID.randomUUID(), kind, label, createdAt, null, expiresAt);
		this.jdbcClient.sql("""
				INSERT INTO access_token (id, kind, label, token_hash, created_at, expires_at)
				VALUES (:id, :kind, :label, :hash, :createdAt, :expiresAt)""")
			.param("id", accessToken.id())
			.param("kind", kind.name())
			.param("label", label)
			.param("hash", hash(token))
			.param("createdAt", timestamp(createdAt))
			.param("expiresAt", (expiresAt != null) ? timestamp(expiresAt) : null)
			.update();
		return new CreatedToken(token, accessToken);
	}

	/** PostgreSQL stores microseconds. */
	private Instant now() {
		return this.clock.instant().truncatedTo(ChronoUnit.MICROS);
	}

	private static String hash(String token) {
		return HexFormat.of().formatHex(Sha256.hash(token));
	}

	private static AccessToken toAccessToken(ResultSet row, int rowNumber) throws SQLException {
		return new AccessToken(row.getObject("id", UUID.class), TokenKind.valueOf(row.getString("kind")),
				row.getString("label"), instant(row, "created_at"), instant(row, "last_used_at"),
				instant(row, "expires_at"));
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		OffsetDateTime time = row.getObject(column, OffsetDateTime.class);
		return (time != null) ? time.toInstant() : null;
	}

	private static OffsetDateTime timestamp(Instant instant) {
		return instant.atOffset(ZoneOffset.UTC);
	}

}
