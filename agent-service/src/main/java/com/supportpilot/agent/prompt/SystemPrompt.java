package com.supportpilot.agent.prompt;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class SystemPrompt {

  private static final Pattern VERSION_LINE = Pattern.compile("(?m)^prompt_version:\\s*(\\S+)\\s*$");

  private final String version;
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
      Matcher matcher = VERSION_LINE.matcher(loaded);
      if (!matcher.find()) {
        throw new IllegalStateException("The prompt version is missing.");
      }
      this.version = matcher.group(1);
      String stripped = matcher.replaceFirst("").strip();
      if (stripped.isBlank()) {
        throw new IllegalStateException("The system prompt is blank.");
      }
      this.text = stripped;
    } catch (IOException ex) {
      throw new IllegalStateException("The system prompt is missing.", ex);
    }
  }

  public String version() {
    return version;
  }

  public String text() {
    return text;
  }
}
