package com.supportpilot.mcp.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.mcp.identity.InspectorCustomer;
import com.supportpilot.mcp.tool.AccountMcpTools;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.jackson.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.transport.WebMvcSseServerTransportProvider;
import java.util.Map;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.lang.Nullable;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

@Configuration
public class McpTransportConfig {

  @Bean
  public WebMvcSseServerTransportProvider webMvcSseServerTransportProvider(ObjectMapper objectMapper) {
    return WebMvcSseServerTransportProvider.builder()
        .jsonMapper(new JacksonMcpJsonMapper(objectMapper))
        .baseUrl("")
        .sseEndpoint("/sse")
        .messageEndpoint("/mcp/message")
        .contextExtractor(McpTransportConfig::customerContext)
        .build();
  }

  private static McpTransportContext customerContext(org.springframework.web.servlet.function.ServerRequest request) {
    String customerId = request.servletRequest().getHeader("X-Customer-Id");
    if (customerId == null || customerId.isBlank()) {
      return McpTransportContext.EMPTY;
    }
    return McpTransportContext.create(Map.of("customerId", customerId.trim()));
  }

  @Bean
  public RouterFunction<ServerResponse> mcpRouterFunction(WebMvcSseServerTransportProvider transportProvider) {
    return transportProvider.getRouterFunction();
  }

  @Bean
  public ToolCallbackProvider accountToolCallbacks(AccountMcpTools tools) {
    ToolCallback[] found = MethodToolCallbackProvider.builder().toolObjects(tools).build().getToolCallbacks();
    ToolCallback[] wrapped = new ToolCallback[found.length];
    for (int index = 0; index < found.length; index++) {
      wrapped[index] = new InspectorToolCallback(found[index]);
    }
    return () -> wrapped;
  }

  private static final class InspectorToolCallback implements ToolCallback {
    private final ToolCallback delegate;

    private InspectorToolCallback(ToolCallback delegate) {
      this.delegate = delegate;
    }

    @Override
    public ToolDefinition getToolDefinition() {
      return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
      return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
      return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
      String customerId = customerId(toolContext);
      boolean setHere = customerId != null && (InspectorCustomer.get() == null || InspectorCustomer.get().isBlank());
      if (setHere) {
        InspectorCustomer.set(customerId);
      }
      try {
        if (toolContext == null) {
          return delegate.call(toolInput);
        }
        return delegate.call(toolInput, toolContext);
      } finally {
        if (setHere) {
          InspectorCustomer.clear();
        }
      }
    }

    private static String customerId(@Nullable ToolContext toolContext) {
      if (toolContext == null) {
        return null;
      }
      return McpToolUtils.getMcpExchange(toolContext)
          .map(exchange -> exchange.transportContext().get("customerId"))
          .map(Object::toString)
          .filter(value -> !value.isBlank())
          .orElse(null);
    }
  }
}
