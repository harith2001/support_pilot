package com.supportpilot.mcp.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class McpProperties {

  private final String token;
  private final String coreBaseUrl;
  private final String coreApiKey;

  public McpProperties(
      @Value("${mcp.token:}") String token,
      @Value("${core.base-url:http://localhost:8081}") String coreBaseUrl,
      @Value("${core.api-key:}") String coreApiKey) {
    this.token = token;
    this.coreBaseUrl = coreBaseUrl;
    this.coreApiKey = coreApiKey;
  }

  public String token() {
    return token;
  }

  public String coreBaseUrl() {
    return coreBaseUrl;
  }

  public String coreApiKey() {
    return coreApiKey;
  }

  @Override
  public String toString() {
    return "McpProperties";
  }
}
