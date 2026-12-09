package com.supportpilot.mcp.config;

import org.springframework.stereotype.Component;

@Component
public class McpTokenStartupGuard {

  public McpTokenStartupGuard(McpProperties properties) {
    if (properties.token() == null || properties.token().isBlank()) {
      throw new IllegalStateException("MCP_SERVER_TOKEN is required");
    }
  }
}
