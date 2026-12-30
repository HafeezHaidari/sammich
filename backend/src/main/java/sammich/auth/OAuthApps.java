package sammich.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Array;
import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import sammich.common.RateLimitedException;

/** Registers apps and recognises them, see "Connecting AI apps" in docs/ARCHITECTURE.md. */
@Service
class OAuthApps {

	static final int MAX_REGISTRATIONS = 10;

	static final int MAX_WITHOUT_TOKEN = 100;

	static final Duration LIFETIME_WITHOUT_TOKEN = Duration.ofDays(1);

	/** Counts per client address. A restart forgets it, but not the limit for all apps together. */
	private final RateLimiter registrations;

	private final JdbcClient jdbcClient;

	private final TransactionTemplate transaction;

	private final Clock clock;

	OAuthApps(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, Clock clock) {
		this.jdbcClient = jdbcClient;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
		this.registrations = new RateLimiter(clock, MAX_REGISTRATIONS, Duration.ofHours(1), "registrations");
	}

	/** @param secret null for an app without a secret. It exists only here, because the database stores its hash. */
	record Registered(OAuthApp app, String secret, Instant createdAt) {
	}

	Registered register(String clientAddress, String name, List<String> redirectUris, boolean withSecret) {
		try {
			this.registrations.countFailure(clientAddress);
		}
		catch (RateLimitedException ex) {
			throw new OAuthException(429, "temporarily_unavailable", "Too many registrations. Try again later.",
					ex.getRetryAfterSeconds());
		}
		String secret = withSecret ? Secrets.random() : null;
		OAuthApp app = new OAuthApp(UUID.randomUUID(), name, withSecret ? Secrets.hash(secret) : null, redirectUris);
		Instant now = AccessTokenService.now(this.clock);
		// Without the first check, a flood of registrations would make all others wait for the lock.
		boolean stored = !isFull(now) && Boolean.TRUE.equals(this.transaction.execute((status) -> insert(app, now)));
		if (!stored) {
			throw new OAuthException(503, "temporarily_unavailable",
					"Too many apps are waiting for their first login. Try again tomorrow.",
					LIFETIME_WITHOUT_TOKEN.toSeconds());
		}
		return new Registered(app, secret, now);
	}

	private boolean isFull(Instant now) {
		return this.jdbcClient.sql("SELECT count(*) FROM oauth_app WHERE connected_at IS NULL AND created_at > :limit")
			.param("limit", AccessTokenService.timestamp(now.minus(LIFETIME_WITHOUT_TOKEN)))
			.query(Integer.class)
			.single() >= MAX_WITHOUT_TOKEN;
	}

	private boolean insert(OAuthApp app, Instant now) {
		// Simultaneous registrations would all see the same number of apps.
		this.jdbcClient.sql("LOCK TABLE oauth_app IN SHARE ROW EXCLUSIVE MODE").update();
		cleanUp(now);
		return this.jdbcClient.sql("""
				INSERT INTO oauth_app (id, name, secret_hash, redirect_uris, created_at)
				SELECT :id, :name, :secretHash, :redirectUris, :now
				WHERE (SELECT count(*) FROM oauth_app WHERE connected_at IS NULL) < :max""")
			.param("id", app.id())
			.param("name", app.name(), Types.VARCHAR)
			.param("secretHash", app.secretHash(), Types.VARCHAR)
			.param("redirectUris", app.redirectUris().toArray(String[]::new))
			.param("now", AccessTokenService.timestamp(now))
			.param("max", MAX_WITHOUT_TOKEN)
			.update() == 1;
	}

	/** Everybody can call this, so nothing is cleaned up for an app that does not exist. */
	Optional<OAuthApp> findAfterCleaningUp(String clientId) {
		if (find(clientId).isEmpty()) {
			return Optional.empty();
		}
		this.transaction.executeWithoutResult((status) -> cleanUp(AccessTokenService.now(this.clock)));
		return find(clientId);
	}

	/**
	 * Removes everything that has expired. An app with a valid code is just getting its first token, and used
	 * codes stay as long as their tokens.
	 */
	private void cleanUp(Instant now) {
		// First, because a registration locks this table first too. Otherwise, both could wait for each other.
		this.jdbcClient.sql("""
				DELETE FROM oauth_app WHERE connected_at IS NULL AND created_at <= :limit
				AND NOT EXISTS (SELECT FROM oauth_code WHERE app_id = oauth_app.id AND expires_at > :now)""")
			.param("limit", AccessTokenService.timestamp(now.minus(LIFETIME_WITHOUT_TOKEN)))
			.param("now", AccessTokenService.timestamp(now))
			.update();
		this.jdbcClient.sql("DELETE FROM oauth_request WHERE expires_at <= :now")
			.param("now", AccessTokenService.timestamp(now))
			.update();
		this.jdbcClient.sql("""
				DELETE FROM oauth_code WHERE expires_at <= :now AND NOT EXISTS (
				    SELECT FROM access_token WHERE id = access_token_id AND revoked_at IS NULL AND expires_at > :now)""")
			.param("now", AccessTokenService.timestamp(now))
			.update();
	}

	/** @param clientId as sent by the app, or null */
	Optional<OAuthApp> find(String clientId) {
		UUID id;
		try {
			id = UUID.fromString(String.valueOf(clientId));
		}
		catch (IllegalArgumentException ex) {
			return Optional.empty();
		}
		// Java also reads shortened forms such as 1-1-1-1-1.
		if (!id.toString().equals(clientId)) {
			return Optional.empty();
		}
		return this.jdbcClient.sql("SELECT id, name, secret_hash, redirect_uris FROM oauth_app WHERE id = :id")
			.param("id", id)
			.query((row, number) -> {
				Array redirectUris = row.getArray("redirect_uris");
				return new OAuthApp(row.getObject("id", UUID.class), row.getString("name"), row.getString("secret_hash"),
						List.of((String[]) redirectUris.getArray()));
			})
			.optional();
	}

	/**
	 * Returns the app if the secret is right, or if it has none and none was sent.
	 *
	 * @param secret null if none was sent
	 */
	Optional<OAuthApp> authenticate(String clientId, String secret) {
		return find(clientId).filter((app) -> {
			if (app.secretHash() == null || secret == null) {
				return app.secretHash() == null && secret == null;
			}
			return MessageDigest.isEqual(app.secretHash().getBytes(StandardCharsets.US_ASCII),
					Secrets.hash(secret).getBytes(StandardCharsets.US_ASCII));
		});
	}

	/** For tests. */
	void forgetRegistrations() {
		this.registrations.reset();
	}

}
