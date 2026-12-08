package com.supportpilot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.supportpilot.core.config.ApiKeyStartupGuard;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ApiKeyStartupGuardTest {

  @Test
  void blankKeyThrows() {
    MockEnvironment environment = new MockEnvironment();
    environment.setProperty("core.api-key", " ");
    IllegalStateException ex = assertThrows(
        IllegalStateException.class, () -> new ApiKeyStartupGuard(environment));
    assertEquals("CORE_API_KEY is required", ex.getMessage());
  }

  @Test
  void emptyKeyThrows() {
    MockEnvironment environment = new MockEnvironment();
    environment.setProperty("core.api-key", "");
    IllegalStateException ex = assertThrows(
        IllegalStateException.class, () -> new ApiKeyStartupGuard(environment));
    assertEquals("CORE_API_KEY is required", ex.getMessage());
  }

  @Test
  void missingKeyThrows() {
    MockEnvironment environment = new MockEnvironment();
    IllegalStateException ex = assertThrows(
        IllegalStateException.class, () -> new ApiKeyStartupGuard(environment));
    assertEquals("CORE_API_KEY is required", ex.getMessage());
  }

  @Test
  void nonBlankKeyConstructs() {
    MockEnvironment environment = new MockEnvironment();
    environment.setProperty("core.api-key", "dev-core-key");
    ApiKeyStartupGuard guard = new ApiKeyStartupGuard(environment);
    assertNotNull(guard);
  }
}
