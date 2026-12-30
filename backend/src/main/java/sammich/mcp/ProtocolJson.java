package sammich.mcp;

import java.io.IOException;
import java.util.Map;
import java.util.function.Supplier;

import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import sammich.common.JsonFields;

/**
 * Reads and writes the messages of the protocol. The MCP SDK reads a message into maps first. Its
 * own mapper would lose digits of decimals there, and drop fields that are null or sent twice, so
 * the checks of a tool would never see them.
 */
class ProtocolJson implements McpJsonMapper {

	private static final JsonMapper MAPPER = JsonMapper.builder()
		.enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
		.enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
		.disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
		.build();

	private final McpJsonMapper delegate = new JacksonMcpJsonMapper(MAPPER);

	/** @param arguments null counts as no fields */
	static JsonFields fields(Map<String, Object> arguments) {
		return JsonFields.of(MAPPER.valueToTree((arguments != null) ? arguments : Map.of()));
	}

	@Override
	public <T> T readValue(String content, Class<T> type) throws IOException {
		return notNull(this.delegate.readValue(content, type));
	}

	@Override
	public <T> T readValue(byte[] content, Class<T> type) throws IOException {
		return notNull(this.delegate.readValue(content, type));
	}

	@Override
	public <T> T readValue(String content, TypeRef<T> type) throws IOException {
		return notNull(this.delegate.readValue(content, type));
	}

	@Override
	public <T> T readValue(byte[] content, TypeRef<T> type) throws IOException {
		return notNull(this.delegate.readValue(content, type));
	}

	/** Used for the message itself. The transport answers an IllegalArgumentException with 400. */
	@Override
	public <T> T convertValue(Object value, Class<T> type) {
		return McpSchema.JSONRPCMessage.class.isAssignableFrom(type) ? this.delegate.convertValue(value, type)
				: params(() -> this.delegate.convertValue(value, type));
	}

	@Override
	public <T> T convertValue(Object value, TypeRef<T> type) {
		return params(() -> this.delegate.convertValue(value, type));
	}

	@Override
	public String writeValueAsString(Object value) throws IOException {
		return this.delegate.writeValueAsString(value);
	}

	@Override
	public byte[] writeValueAsBytes(Object value) throws IOException {
		return this.delegate.writeValueAsBytes(value);
	}

	/** The SDK does not expect that a message is just "null". */
	private static <T> T notNull(T value) throws IOException {
		if (value == null) {
			throw new IOException("The message is null");
		}
		return value;
	}

	/** The SDK would send the message of any other exception to the client, with class names and input. */
	private static <T> T params(Supplier<T> conversion) {
		T params = null;
		try {
			params = conversion.get();
		}
		catch (IllegalArgumentException ex) {
			// Reported below.
		}
		if (params == null) {
			throw McpError.builder(McpSchema.ErrorCodes.INVALID_PARAMS).message("The parameters are not valid.").build();
		}
		return params;
	}

}
