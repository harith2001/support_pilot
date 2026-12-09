package com.supportpilot.agent.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AgentProperties {

  private final String jwtSecret;
  private final String coreBaseUrl;
  private final String coreApiKey;
  private final String llmApiKey;
  private final String llmProvider;
  private final String llmModel;
  private final String mcpToken;
  private final String llmBaseUrl;

  public AgentProperties(
      String jwtSecret,
      String coreBaseUrl,
      String coreApiKey,
      String llmApiKey,
      String llmProvider,
      String llmModel) {
    this(jwtSecret, coreBaseUrl, coreApiKey, llmApiKey, llmProvider, llmModel, "", "");
  }

  @Autowired
  public AgentProperties(
      @Value("${agent.jwt-secret:}") String jwtSecret,
      @Value("${core.base-url:http://localhost:8081}") String coreBaseUrl,
      @Value("${core.api-key:}") String coreApiKey,
      @Value("${llm.api-key:}") String llmApiKey,
      @Value("${llm.provider:anthropic}") String llmProvider,
      @Value("${llm.model:}") String llmModel,
      @Value("${mcp.token:}") String mcpToken,
      @Value("${llm.base-url:}") String llmBaseUrl) {
    this.jwtSecret = jwtSecret;
    this.coreBaseUrl = coreBaseUrl;
    this.coreApiKey = coreApiKey;
    this.llmApiKey = llmApiKey;
    this.llmProvider = llmProvider;
    this.llmModel = llmModel;
    this.mcpToken = mcpToken;
    this.llmBaseUrl = llmBaseUrl;
  }

  public String jwtSecret() {
    return jwtSecret;
  }

  public String coreBaseUrl() {
    return coreBaseUrl;
  }

  public String coreApiKey() {
    return coreApiKey;
  }

  public String llmApiKey() {
    return llmApiKey;
  }

  public String llmProvider() {
    return llmProvider;
  }

  public String llmModel() {
    return llmModel;
  }

  public String mcpToken() {
    return mcpToken;
  }

  public String llmBaseUrl() {
    return llmBaseUrl;
  }

  @Override
  public String toString() {
    return "AgentProperties";
  }
}
