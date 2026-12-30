package sammich.mcp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import sammich.auth.Credential;
import sammich.common.ApiException;
import sammich.common.ErrorCode;
import sammich.common.ExceptionDescription;
import sammich.common.JsonFields;
import sammich.common.NotFoundException;
import sammich.common.ValidationException;

/** Runs tools and turns results and exceptions into one text content with JSON. */
@Component
class ToolCalls {

	/** Key of the {@link Credential} in the context of a request. */
	static final String CREDENTIAL = "credential";

	private static final Logger logger = LoggerFactory.getLogger(ToolCalls.class);

	/** The mapper of the REST controllers, so that results look the same. */
	private final JsonMapper jsonMapper;

	ToolCalls(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	SyncToolSpecification specification(McpTool tool) {
		return new SyncToolSpecification(tool.definition(), (context, request) -> call(tool, context, request));
	}

	/** Catches everything, because the MCP SDK would send the message of an exception to the client. */
	private CallToolResult call(McpTool tool, McpTransportContext context, CallToolRequest request) {
		try {
			Object result = tool.call(ProtocolJson.fields(request.arguments()),
					(Credential) context.get(CREDENTIAL));
			return result(this.jsonMapper.writeValueAsString(result), false);
		}
		catch (ValidationException ex) {
			return error(ErrorCode.VALIDATION_FAILED, "The request is not valid.", Map.of("errors", ex.getErrors()));
		}
		catch (NotFoundException ex) {
			return error(ErrorCode.NOT_FOUND, ex.getMessage(), Map.of());
		}
		catch (ApiException ex) {
			return error(ex.getCode(), ex.getMessage(), ex.getProperties());
		}
		catch (Throwable ex) {
			logger.error("Unexpected error: {}", ExceptionDescription.of(ex));
			return error(ErrorCode.INTERNAL_ERROR, "An unexpected error occurred.", Map.of());
		}
	}

	private CallToolResult error(ErrorCode code, String message, Map<String, Object> properties) {
		Map<String, Object> error = new LinkedHashMap<>();
		error.put("code", code);
		error.put("message", message);
		error.putAll(properties);
		return result(this.jsonMapper.writeValueAsString(error), true);
	}

	private static CallToolResult result(String json, boolean isError) {
		return CallToolResult.builder().content(List.of(TextContent.builder(json).build())).isError(isError).build();
	}

}
