package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.supportpilot.agent.config.AgentProperties;
import com.supportpilot.agent.config.AgentStartupGuard;
import org.junit.jupiter.api.Test;

class AgentStartupGuardTest {

  @Test
  void blankJwtSecretThrows() {
    AgentProperties properties = properties(" ", "core-key", "", "anthropic", "");
    IllegalStateException ex = assertThrows(IllegalStateException.class, () -> new AgentStartupGuard(properties));
    assertEquals("JWT_SECRET is required", ex.getMessage());
  }

  @Test
  void blankCoreKeyThrows() {
    AgentProperties properties = properties("jwt-secret", " ", "", "anthropic", "");
    IllegalStateException ex = assertThrows(IllegalStateException.class, () -> new AgentStartupGuard(properties));
    assertEquals("CORE_API_KEY is required", ex.getMessage());
  }

  @Test
  void nonBlankPairConstructs() {
    AgentProperties properties = properties("jwt-secret", "core-key", "", "anthropic", "");
    assertDoesNotThrow(() -> new AgentStartupGuard(properties));
  }

  @Test
  void blankModelThrowsWhenKeyIsPresent() {
    AgentProperties properties = properties("jwt-secret", "core-key", "llm-key", "anthropic", " ");
    IllegalStateException ex = assertThrows(IllegalStateException.class, () -> new AgentStartupGuard(properties));
    assertEquals("LLM_MODEL is required", ex.getMessage());
  }

  @Test
  void invalidProviderThrowsWhenKeyIsPresent() {
    AgentProperties properties = properties("jwt-secret", "core-key", "llm-key", "other", "claude");
    IllegalStateException ex = assertThrows(IllegalStateException.class, () -> new AgentStartupGuard(properties));
    assertEquals("LLM_PROVIDER is invalid", ex.getMessage());
  }

  private static AgentProperties properties(
      String jwtSecret, String coreApiKey, String llmApiKey, String provider, String model) {
    return new AgentProperties(jwtSecret, "http://localhost:8081", coreApiKey, llmApiKey, provider, model);
  }
}
