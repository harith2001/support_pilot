package com.supportpilot.agent.prompt;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class SystemPrompt {

  private final String text;

  public SystemPrompt() {
    ClassPathResource resource = new ClassPathResource("prompts/system.md");
    if (!resource.exists()) {
      throw new IllegalStateException("The system prompt is missing.");
    }
    try {
      String loaded = resource.getContentAsString(StandardCharsets.UTF_8);
      if (loaded.isBlank()) {
        throw new IllegalStateException("The system prompt is blank.");
      }
      this.text = loaded;
    } catch (IOException ex) {
      throw new IllegalStateException("The system prompt is missing.", ex);
    }
  }

  public String text() {
    return text;
  }
}
