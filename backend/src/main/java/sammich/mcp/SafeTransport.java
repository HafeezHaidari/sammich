package sammich.mcp;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpStatelessServerHandler;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema.JSONRPCNotification;
import io.modelcontextprotocol.spec.McpSchema.JSONRPCRequest;
import io.modelcontextprotocol.spec.McpSchema.JSONRPCResponse;
import io.modelcontextprotocol.spec.McpStatelessServerTransport;
import reactor.core.publisher.Mono;

/**
 * Answers unreadable parameters of a tool call with an error of the protocol. The MCP SDK reads them
 * outside of its own error handling, so the client would get status 500.
 */
record SafeTransport(McpStatelessServerTransport delegate) implements McpStatelessServerTransport {

	@Override
	public void setMcpHandler(McpStatelessServerHandler handler) {
		this.delegate.setMcpHandler(new McpStatelessServerHandler() {
			@Override
			public Mono<JSONRPCResponse> handleRequest(McpTransportContext context, JSONRPCRequest request) {
				try {
					return handler.handleRequest(context, request);
				}
				catch (McpError ex) {
					return Mono.just(JSONRPCResponse.error(request.id(), ex.getJsonRpcError()));
				}
			}

			@Override
			public Mono<Void> handleNotification(McpTransportContext context, JSONRPCNotification notification) {
				return handler.handleNotification(context, notification);
			}
		});
	}

	@Override
	public Mono<Void> closeGracefully() {
		return this.delegate.closeGracefully();
	}

}
