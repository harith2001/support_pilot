package com.supportpilot.agent.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.agent.tool.McpToolGateway;
import com.supportpilot.agent.tool.PinnedToolCallback;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import io.modelcontextprotocol.json.jackson.JacksonMcpJsonMapper;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.ai.mcp.SyncMcpToolCallback;
import org.springframework.ai.mcp.client.autoconfigure.NamedClientMcpTransport;
import org.springframework.ai.mcp.client.autoconfigure.properties.McpSseClientProperties;
import org.springframework.ai.mcp.client.autoconfigure.properties.McpSseClientProperties.SseParameters;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(McpSseClientProperties.class)
public class McpClientConfig {

  @Bean
  public List<NamedClientMcpTransport> mcpHttpClientTransports(
      McpSseClientProperties sseProperties, ObjectMapper objectMapper, AgentProperties properties) {
    List<NamedClientMcpTransport> transports = new ArrayList<>();
    for (Map.Entry<String, SseParameters> entry : sseProperties.getConnections().entrySet()) {
      SseParameters parameters = entry.getValue();
      String sseEndpoint = parameters.sseEndpoint() == null || parameters.sseEndpoint().isBlank()
          ? "/sse"
          : parameters.sseEndpoint();
      String token = properties.mcpToken() == null ? "" : properties.mcpToken();
      var transport = HttpClientSseClientTransport.builder(parameters.url())
          .sseEndpoint(sseEndpoint)
          .customizeRequest(builder -> builder.header("Authorization", "Bearer " + token))
          .jsonMapper(new JacksonMcpJsonMapper(objectMapper))
          .build();
      transports.add(new NamedClientMcpTransport(entry.getKey(), transport));
    }
    return transports;
  }

  @Bean
  public McpToolGateway mcpToolGateway(List<McpSyncClient> clients, ObjectMapper objectMapper) {
    List<ToolCallback> pinned = new ArrayList<>();
    for (McpSyncClient client : clients) {
      for (McpSchema.Tool tool : client.listTools().tools()) {
        ToolCallback raw = new SyncMcpToolCallback(client, tool);
        pinned.add(new PinnedToolCallback(raw, tool.name(), objectMapper));
      }
    }
    return new McpToolGateway(pinned, objectMapper);
  }
}
