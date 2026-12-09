package com.supportpilot.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import io.modelcontextprotocol.json.jackson.JacksonMcpJsonMapper;
import java.time.Duration;

final class McpClients {

  private McpClients() {}

  static McpSyncClient open(int port, String token, String customerId) {
    var transport = HttpClientSseClientTransport.builder("http://127.0.0.1:" + port)
        .sseEndpoint("/sse")
        .customizeRequest(builder -> {
          builder.header("Authorization", "Bearer " + token);
          if (customerId != null) {
            builder.header("X-Customer-Id", customerId);
          }
        })
        .jsonMapper(new JacksonMcpJsonMapper(new ObjectMapper()))
        .build();
    McpSyncClient client = McpClient.sync(transport).requestTimeout(Duration.ofSeconds(20)).build();
    client.initialize();
    return client;
  }
}
