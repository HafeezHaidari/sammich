package sammich.mcp;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpServer.StatelessSyncSpecification;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpStatelessServerTransport;
import org.springframework.ai.mcp.customizer.McpServerCustomizer;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.function.HandlerFunction;
import org.springframework.web.servlet.function.RequestPredicates;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

/** Completes the MCP server that Spring AI creates from application.yaml. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
class McpConfiguration {

	private static final String PATH = "/mcp";

	/** Sorted by name, so that the list never depends on the order of the beans. */
	@Bean
	List<SyncToolSpecification> toolSpecifications(List<McpTool> tools, ToolCalls calls) {
		return tools.stream()
			.sorted(Comparator.comparing((tool) -> tool.definition().name()))
			.map(calls::specification)
			.toList();
	}

	@Bean
	McpServerCustomizer<StatelessSyncSpecification> mcpServer() {
		// The tools check their input themselves. The check of the SDK has other messages, and logs values.
		return (server) -> server.jsonMapper(new ProtocolJson()).validateToolInputs(false);
	}

	/** Passes the credential on explicitly, so that it does not depend on the thread a tool runs on. */
	@Bean
	McpServerCustomizer<WebMvcStatelessServerTransport.Builder> mcpTransport() {
		return (transport) -> transport.jsonMapper(new ProtocolJson())
			.contextExtractor((request) -> McpTransportContext
				.create(Map.of(ToolCalls.CREDENTIAL, ((Authentication) request.principal().orElseThrow()).getPrincipal())));
	}

	/** The server uses this one, and the router function the original. */
	@Bean
	@Primary
	McpStatelessServerTransport safeTransport(WebMvcStatelessServerTransport transport) {
		return new SafeTransport(transport);
	}

	/**
	 * Replaces the router function of Spring AI, which has this name, by one with the errors of REST.
	 * The original answers with serialised exceptions, including their stack traces.
	 */
	@Bean
	RouterFunction<ServerResponse> webMvcStatelessServerRouterFunction(WebMvcStatelessServerTransport transport) {
		return RouterFunctions.route()
			.add(transport.getRouterFunction())
			// The transport knows only GET and POST. The filter rejects everything else.
			.route(RequestPredicates.path(PATH), (request) -> ServerResponse.status(HttpStatus.METHOD_NOT_ALLOWED).build())
			.filter(McpConfiguration::handle)
			.build();
	}

	/** ApiExceptionHandler answers the exceptions. */
	private static ServerResponse handle(ServerRequest request, HandlerFunction<ServerResponse> transport)
			throws Exception {
		if (!request.method().equals(HttpMethod.POST)) {
			throw new HttpRequestMethodNotSupportedException(request.method().name(), List.of(HttpMethod.POST.name()));
		}
		MediaType contentType = request.headers().contentType().orElse(null);
		if (contentType == null || !contentType.equalsTypeAndSubtype(MediaType.APPLICATION_JSON)) {
			throw new HttpMediaTypeNotSupportedException(contentType, List.of(MediaType.APPLICATION_JSON));
		}
		// The protocol demands both, and the transport would answer 400.
		if (!request.headers().accept().containsAll(List.of(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM))) {
			throw new HttpMediaTypeNotAcceptableException(List.of(MediaType.APPLICATION_JSON));
		}
		ServerResponse response = transport.handle(request);
		if (response.statusCode().isError()) {
			throw new ResponseStatusException(response.statusCode());
		}
		return response;
	}

}
