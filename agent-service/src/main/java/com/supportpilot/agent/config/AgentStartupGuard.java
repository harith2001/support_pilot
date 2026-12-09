package com.supportpilot.agent.config;

import org.springframework.stereotype.Component;

@Component
public class AgentStartupGuard {

  public AgentStartupGuard(AgentProperties properties) {
    if (isBlank(properties.jwtSecret())) {
      throw new IllegalStateException("JWT_SECRET is required");
    }
    if (isBlank(properties.coreApiKey())) {
      throw new IllegalStateException("CORE_API_KEY is required");
    }
    if (isBlank(properties.llmApiKey())) {
      return;
    }
    if (isBlank(properties.llmModel())) {
      throw new IllegalStateException("LLM_MODEL is required");
    }
    String provider = properties.llmProvider();
    if (!"anthropic".equals(provider) && !"openai".equals(provider)) {
      throw new IllegalStateException("LLM_PROVIDER is invalid");
    }
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
