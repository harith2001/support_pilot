package com.supportpilot.agent.config;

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

  public AgentProperties(
      @Value("${agent.jwt-secret:}") String jwtSecret,
      @Value("${core.base-url:http://localhost:8081}") String coreBaseUrl,
      @Value("${core.api-key:}") String coreApiKey,
      @Value("${llm.api-key:}") String llmApiKey,
      @Value("${llm.provider:anthropic}") String llmProvider,
      @Value("${llm.model:}") String llmModel) {
    this.jwtSecret = jwtSecret;
    this.coreBaseUrl = coreBaseUrl;
    this.coreApiKey = coreApiKey;
    this.llmApiKey = llmApiKey;
    this.llmProvider = llmProvider;
    this.llmModel = llmModel;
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

  @Override
  public String toString() {
    return "AgentProperties";
  }
}
