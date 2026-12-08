package com.supportpilot.core.config;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class ApiKeyStartupGuard {

  public ApiKeyStartupGuard(Environment environment) {
    String apiKey = environment.getProperty("core.api-key");
    if (apiKey == null || apiKey.isBlank()) {
      throw new IllegalStateException("CORE_API_KEY is required");
    }
  }
}
