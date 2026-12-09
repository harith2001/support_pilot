package com.supportpilot.eval;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PromptVersion {

  private static final Pattern LINE = Pattern.compile("(?m)^prompt_version:\\s*(\\S+)\\s*$");

  private final String version;
  private final String modelText;

  private PromptVersion(String version, String modelText) {
    this.version = version;
    this.modelText = modelText;
  }

  public static PromptVersion load(Path file) throws IOException {
    String raw = Files.readString(file);
    Matcher matcher = LINE.matcher(raw);
    if (!matcher.find()) {
      throw new IllegalStateException("The prompt version is missing.");
    }
    return new PromptVersion(matcher.group(1), matcher.replaceFirst("").strip());
  }

  public String version() {
    return version;
  }

  public String modelText() {
    return modelText;
  }
}
