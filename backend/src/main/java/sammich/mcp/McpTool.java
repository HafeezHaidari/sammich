package sammich.mcp;

import io.modelcontextprotocol.spec.McpSchema.Tool;

import sammich.auth.Credential;
import sammich.common.JsonFields;

/** A tool for AI apps. Every bean of this type is offered at /mcp, see "MCP tools" in docs/ARCHITECTURE.md. */
public interface McpTool {

	/** Name, texts, hints and input schema. */
	Tool definition();

	/**
	 * Runs the tool. Exceptions become the same error codes as for REST.
	 *
	 * @param input the arguments. The tool must call {@link JsonFields#throwIfInvalid}, because
	 * nothing else checks them.
	 * @param credential the token that was used
	 * @return the result, written like a REST response
	 */
	Object call(JsonFields input, Credential credential);

}
