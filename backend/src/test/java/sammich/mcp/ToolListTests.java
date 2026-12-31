package sammich.mcp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import io.modelcontextprotocol.spec.McpSchema.InitializeResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;

import static org.assertj.core.api.Assertions.assertThat;

/** What a client learns about the server. */
class ToolListTests extends McpTests {

	@Test
	void introducesItself() {
		InitializeResult server = this.client.getCurrentInitializationResult();

		assertThat(server.protocolVersion()).isEqualTo("2025-11-25");
		assertThat(server.serverInfo().name()).isEqualTo("sammich");
		assertThat(server.serverInfo().version()).matches("\\d+\\.\\d+\\.\\d+(-SNAPSHOT)?");
		assertThat(server.instructions()).startsWith("Sammich is").contains("kcal, not kJ", "search_products", "lookup_barcode", "estimate", "suggest_targets", "never guessed",
				"explicitly agreed");
		assertThat(server.capabilities().tools()).isNotNull();
		assertThat(server.capabilities().tools().listChanged()).isFalse();
		assertThat(server.capabilities().resources()).isNull();
		assertThat(server.capabilities().prompts()).isNull();
		assertThat(server.capabilities().completions()).isNull();
		assertThat(server.capabilities().logging()).isNull();
	}

	@Test
	void clientListsAllTools() {
		assertThat(this.client.listTools().tools()).extracting(Tool::name)
			.containsExactly("delete_entry", "get_day", "get_targets", "log_meal", "lookup_barcode", "save_product",
					"search_products", "set_targets", "suggest_targets", "update_entry");
	}

	/**
	 * Every change of the interface has to change the file too, so it is visible in a review. After an
	 * intended change, copy target/mcp-tools.json over it.
	 */
	@Test
	void toolListIsTheReviewedOne() throws IOException {
		JsonNode tools = json(raw("{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"tools/list\"}")).path("result")
			.path("tools");
		String actual = this.json.writer().with(SerializationFeature.INDENT_OUTPUT).writeValueAsString(tools) + "\n";
		Files.writeString(Path.of("target", "mcp-tools.json"), actual);

		assertThat(actual)
			.isEqualTo(new ClassPathResource("mcp-tools.json").getContentAsString(StandardCharsets.UTF_8));
	}

	@Test
	void everyObjectRejectsUnknownFieldsAndEveryFieldIsDescribed() {
		JsonNode tools = json(raw("{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"tools/list\"}")).path("result")
			.path("tools");

		assertThat(tools).hasSize(10);
		for (JsonNode tool : tools) {
			assertThat(tool.path("title").asString()).isNotBlank();
			assertThat(tool.path("annotations").path("openWorldHint").booleanValue()).as(tool.path("name").asString())
				.isEqualTo(tool.path("name").asString().equals("lookup_barcode"));
			assertThat(tool.has("outputSchema")).isFalse();
			checkObject(tool.path("inputSchema"));
		}
	}

	/** See {@link InputSchema}. At least one large provider refuses or does not document every other keyword. */
	private static final Set<String> KEYWORDS = Set.of("type", "description", "properties", "required",
			"additionalProperties", "items", "enum", "minLength", "maxLength", "minItems");

	private static void checkObject(JsonNode schema) {
		assertThat(KEYWORDS).containsAll(schema.propertyNames());
		assertThat(schema.path("additionalProperties").isBoolean()).isTrue();
		assertThat(schema.path("additionalProperties").booleanValue()).isFalse();
		assertThat(schema.path("required").isArray()).isTrue();
		for (JsonNode property : schema.path("properties")) {
			assertThat(KEYWORDS).containsAll(property.propertyNames());
			assertThat(property.path("minItems").asInt(1)).isEqualTo(1);
			assertThat(property.path("description").asString()).isNotBlank();
			assertThat(property.path("type").asString()).isNotBlank();
			if (property.has("properties")) {
				checkObject(property);
			}
			if (property.has("items")) {
				checkObject(property.path("items"));
			}
		}
	}

}
