package com.supportpilot.mcp.config;

import org.springframework.stereotype.Component;

@Component
public class CoreApiKeyStartupGuard {

  public CoreApiKeyStartupGuard(McpProperties properties) {
    if (properties.coreApiKey() == null || properties.coreApiKey().isBlank()) {
      throw new IllegalStateException("CORE_API_KEY is required");
    }
  }
}
