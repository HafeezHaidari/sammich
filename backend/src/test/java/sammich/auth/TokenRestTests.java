package sammich.auth;

import java.net.http.HttpResponse;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

class TokenRestTests extends AuthTests {

	private String session;

	@BeforeEach
	void logIn() {
		this.session = credential(TokenKind.SESSION);
	}

	private HttpResponse<String> create(String json) {
		return send(withJson(session(TOKENS, this.session), "POST", json));
	}

	private HttpResponse<String> revoke(String id) {
		return send(session(TOKENS + "/" + id, this.session).DELETE());
	}

	private String list() {
		return send(session(TOKENS, this.session).GET()).body();
	}

	@Test
	void tokenCanBeCreatedUsedListedAndRevoked() {
		this.clock.set("2026-12-29T18:43:00Z");
		HttpResponse<String> response = create("{\"kind\": \"WIDGET\", \"label\": \"\u00a0iPhone widget \"}");

		assertThat(response.statusCode()).isEqualTo(201);
		String token = json(response).path("token").asString();
		String id = json(response).path("accessToken").path("id").asString();
		assertThat(token).matches("sammich_[A-Za-z0-9_-]{43}");
		String accessToken = "{\"id\":\"" + id + "\",\"kind\":\"WIDGET\",\"label\":\"iPhone widget\","
				+ "\"createdAt\":\"2026-12-29T18:43:00Z\",\"lastUsedAt\":%s,\"expiresAt\":null}";
		assertThat(response.body())
			.isEqualTo("{\"token\":\"" + token + "\",\"accessToken\":" + accessToken.formatted("null") + "}");
		assertThat(this.jdbcTemplate.queryForList("SELECT t::text FROM access_token t", String.class)).hasSize(2)
			.noneMatch((row) -> row.contains(token) || row.contains(token.substring("sammich_".length())));
		assertThat((String) stored("token_hash", UUID.fromString(id))).matches("[0-9a-f]{64}");

		assertThat(send(bearer(TODAY, token).GET()).statusCode()).isEqualTo(200);
		assertThat(list()).startsWith("{\"tokens\":[" + accessToken.formatted("\"2026-12-29T18:43:00Z\"") + ",{")
			.contains("\"kind\":\"SESSION\",\"label\":\"Dashboard\"")
			.doesNotContain(token, this.session, "hash");

		HttpResponse<String> revoked = revoke(id);
		assertThat(revoked.statusCode()).isEqualTo(204);
		assertThat(revoked.body()).isEmpty();
		assertUnauthorized(send(bearer(TODAY, token).GET()));
		assertThat(list()).doesNotContain(id);
		assertThat(stored("revoked_at", UUID.fromString(id))).isNotNull();
	}

	@Test
	void listsOnlyValidOnesNewestFirst() {
		this.clock.set("2026-12-29T18:43:00Z");
		create("{\"kind\": \"ASSISTANT\", \"label\": \"First\"}");
		this.clock.set("2026-12-29T18:44:00Z");
		create("{\"kind\": \"SHORTCUT\", \"label\": \"Second\"}");
		this.clock.set("2026-12-29T18:45:00Z");
		create("{\"kind\": \"WIDGET\", \"label\": \"Expired\"}");
		this.jdbcTemplate.update("UPDATE access_token SET expires_at = '2026-12-29T18:45:00Z' WHERE label = 'Expired'");

		List<String> labels = json(send(session(TOKENS, this.session).GET())).path("tokens")
			.values()
			.stream()
			.map((token) -> token.path("label").asString())
			.toList();

		assertThat(labels).containsExactly("Second", "First", "Dashboard");
	}

	@Test
	void onlyValidTokensCanBeRevoked() {
		String id = json(create("{\"kind\": \"ASSISTANT\", \"label\": \"Example\"}")).path("accessToken").path("id").asString();
		assertThat(revoke(id).statusCode()).isEqualTo(204);
		Object revokedAt = stored("revoked_at", UUID.fromString(id));
		this.clock.set("2026-12-29T19:00:00Z");

		assertProblem(revoke(id), 404, "NOT_FOUND");
		assertThat(stored("revoked_at", UUID.fromString(id))).isEqualTo(revokedAt);
		assertProblem(revoke(UNKNOWN_ID), 404, "NOT_FOUND");
		assertProblem(revoke("x"), 400, "VALIDATION_FAILED");
		String expired = json(create("{\"kind\": \"ASSISTANT\", \"label\": \"Example\"}")).path("accessToken").path("id").asString();
		this.jdbcTemplate.update("UPDATE access_token SET expires_at = '2026-12-29T19:00:00Z' WHERE id = ?::uuid", expired);
		assertProblem(revoke(expired), 404, "NOT_FOUND");
	}

	@Test
	void sessionCanBeRevokedThroughList() {
		String other = credential(TokenKind.SESSION);
		UUID id = this.jdbcTemplate.queryForObject("SELECT id FROM access_token WHERE token_hash = ?", UUID.class,
				HexFormat.of().formatHex(Sha256.hash(other)));

		assertThat(revoke(id.toString()).statusCode()).isEqualTo(204);

		assertUnauthorizedWithoutSession(send(session(TODAY, other).GET()));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"{\"label\": \"x\"}                               | kind  | is required",
			"{\"kind\": \"SESSION\", \"label\": \"x\"}        | kind  | must be ASSISTANT or SHORTCUT or WIDGET",
			"{\"kind\": \"widget\", \"label\": \"x\"}         | kind  | must be ASSISTANT or SHORTCUT or WIDGET",
			"{\"kind\": \"WIDGET\"}                           | label | is required",
			"{\"kind\": \"WIDGET\", \"label\": \" \\u00a0\"}  | label | is required",
			"{\"kind\": \"WIDGET\", \"label\": 1}             | label | must be a text",
			"{\"kind\": \"WIDGET\", \"label\": \"a\\u0000\"}  | label | contains invalid characters",
			"{\"kind\": \"WIDGET\", \"label\": \"x\", \"expiresAt\": null} | expiresAt | is not a known field" })
	void rejectsInvalidInput(String body, String field, String message) {
		JsonNode problem = assertProblem(create(body), 400, "VALIDATION_FAILED");

		assertThat(problem.path("errors")).hasSize(1);
		assertThat(problem.path("errors").get(0).path("field").asString()).isEqualTo(field);
		assertThat(problem.path("errors").get(0).path("message").asString()).isEqualTo(message);
	}

	@Test
	void labelHasAtMost100Characters() {
		assertThat(create("{\"kind\": \"WIDGET\", \"label\": \"" + "🥪".repeat(100) + "\"}").statusCode()).isEqualTo(201);
		assertProblem(create("{\"kind\": \"WIDGET\", \"label\": \"" + "x".repeat(101) + "\"}"), 400, "VALIDATION_FAILED");
	}

}
