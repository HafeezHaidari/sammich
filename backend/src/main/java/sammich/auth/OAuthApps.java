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

	private static final String HAS_OPEN_REQUEST = "EXISTS ("
			+ "SELECT FROM oauth_request WHERE app_id = oauth_app.id AND expires_at > :now)";

	private static final String HAS_VALID_CODE = "EXISTS ("
			+ "SELECT FROM oauth_code WHERE app_id = oauth_app.id AND expires_at > :now)";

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
		// Without the first check, registrations that are refused anyway would wait for the lock.
		boolean stored = !isFull(now) && Boolean.TRUE.equals(this.transaction.execute((status) -> insert(app, now)));
		if (!stored) {
			throw new OAuthException(503, "temporarily_unavailable",
					"Too many apps are waiting for their first login. Try again in 10 minutes.",
					OAuthConnections.REQUEST_LIFETIME.toSeconds());
		}
		return new Registered(app, secret, now);
	}

	/** Whether no waiting app can make room. An app that is older than a day stays only for a valid code. */
	private boolean isFull(Instant now) {
		return this.jdbcClient.sql("SELECT count(*) FROM oauth_app WHERE connected_at IS NULL AND (" + HAS_VALID_CODE
				+ " OR created_at > :limit AND " + HAS_OPEN_REQUEST + ")")
			.param("limit", AccessTokenService.timestamp(now.minus(LIFETIME_WITHOUT_TOKEN)))
			.param("now", AccessTokenService.timestamp(now))
			.query(Integer.class)
			.single() >= MAX_WITHOUT_TOKEN;
	}

	private boolean insert(OAuthApp app, Instant now) {
		// Simultaneous registrations would all see the same number of apps.
		this.jdbcClient.sql("LOCK TABLE oauth_app IN SHARE ROW EXCLUSIVE MODE").update();
		removeExpiredApps(now);
		boolean hasRoom = countWaiting() < MAX_WITHOUT_TOKEN || removeOldestUnused(now);
		removeExpiredRequestsAndCodes(now);
		if (!hasRoom) {
			return false;
		}
		this.jdbcClient.sql("""
				INSERT INTO oauth_app (id, name, secret_hash, redirect_uris, created_at)
				VALUES (:id, :name, :secretHash, :redirectUris, :now)""")
			.param("id", app.id())
			.param("name", app.name(), Types.VARCHAR)
			.param("secretHash", app.secretHash(), Types.VARCHAR)
			.param("redirectUris", app.redirectUris().toArray(String[]::new))
			.param("now", AccessTokenService.timestamp(now))
			.update();
		return true;
	}

	private int countWaiting() {
		return this.jdbcClient.sql("SELECT count(*) FROM oauth_app WHERE connected_at IS NULL")
			.query(Integer.class)
			.single();
	}

	/**
	 * Removes the oldest waiting app that has neither an open request nor a valid code. An app that is just getting
	 * one is locked, and skipped.
	 */
	private boolean removeOldestUnused(Instant now) {
		String unused = "connected_at IS NULL AND NOT " + HAS_OPEN_REQUEST + " AND NOT " + HAS_VALID_CODE;
		while (true) {
			Optional<UUID> oldest = this.jdbcClient.sql("SELECT id FROM oauth_app WHERE " + unused
					+ " ORDER BY created_at, id LIMIT 1 FOR UPDATE SKIP LOCKED")
				.param("now", AccessTokenService.timestamp(now))
				.query(UUID.class)
				.optional();
			if (oldest.isEmpty()) {
				return false;
			}
			// The app may have got a request just before it was locked. Only a new statement sees that.
			if (this.jdbcClient.sql("DELETE FROM oauth_app WHERE id = :id AND " + unused)
				.param("id", oldest.get())
				.param("now", AccessTokenService.timestamp(now))
				.update() == 1) {
				return true;
			}
		}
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
	 * Removes everything that has expired. Apps come first, as everywhere. Rows that somebody else uses are skipped,
	 * because waiting for them could end in a deadlock. The next call removes them.
	 */
	private void cleanUp(Instant now) {
		removeExpiredApps(now);
		removeExpiredRequestsAndCodes(now);
	}

	/** An app with a valid code is just getting its first token. */
	private void removeExpiredApps(Instant now) {
		List<UUID> expired = this.jdbcClient.sql("""
				SELECT id FROM oauth_app WHERE connected_at IS NULL AND created_at <= :limit
				ORDER BY id FOR UPDATE SKIP LOCKED""")
			.param("limit", AccessTokenService.timestamp(now.minus(LIFETIME_WITHOUT_TOKEN)))
			.query(UUID.class)
			.list();
		if (!expired.isEmpty()) {
			// As above, only a new statement sees a code that was stored just before the lock.
			this.jdbcClient.sql("DELETE FROM oauth_app WHERE id IN (:ids) AND NOT " + HAS_VALID_CODE)
				.param("ids", expired)
				.param("now", AccessTokenService.timestamp(now))
				.update();
		}
	}

	/** Used codes stay as long as their tokens. */
	private void removeExpiredRequestsAndCodes(Instant now) {
		this.jdbcClient.sql("""
				DELETE FROM oauth_request WHERE id IN (
				    SELECT id FROM oauth_request WHERE expires_at <= :now FOR UPDATE SKIP LOCKED)""")
			.param("now", AccessTokenService.timestamp(now))
			.update();
		this.jdbcClient.sql("""
				DELETE FROM oauth_code WHERE code_hash IN (
				    SELECT code_hash FROM oauth_code WHERE expires_at <= :now AND NOT EXISTS (
				        SELECT FROM access_token WHERE id = access_token_id AND revoked_at IS NULL AND expires_at > :now)
				    FOR UPDATE SKIP LOCKED)""")
			.param("now", AccessTokenService.timestamp(now))
			.update();
	}

	/**
	 * Keeps the app from being removed until the end of the transaction. Must come before any lock on its requests
	 * and codes, because removing an app locks them in this order too.
	 *
	 * @return false if the app does not exist any more
	 */
	boolean keep(UUID id) {
		return this.jdbcClient.sql("SELECT id FROM oauth_app WHERE id = :id FOR KEY SHARE")
			.param("id", id)
			.query(UUID.class)
			.optional()
			.isPresent();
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
