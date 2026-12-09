package com.supportpilot.agent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class EnvFile {

  private EnvFile() {}

  static void load() {
    Path dir = Path.of(System.getProperty("user.dir", ".")).toAbsolutePath();
    for (int i = 0; i < 6 && dir != null; i++) {
      Path file = dir.resolve(".env");
      if (Files.isRegularFile(file)) {
        apply(file);
        return;
      }
      dir = dir.getParent();
    }
  }

  static void apply(Path file) {
    try {
      for (String raw : Files.readAllLines(file)) {
        String line = raw.trim();
        if (line.isEmpty() || line.startsWith("#")) {
          continue;
        }
        int split = line.indexOf('=');
        if (split <= 0) {
          continue;
        }
        String key = line.substring(0, split).trim();
        String value = unquote(line.substring(split + 1).trim());
        if (System.getenv(key) != null || System.getProperty(key) != null) {
          continue;
        }
        System.setProperty(key, value);
      }
    } catch (IOException ex) {
      throw new IllegalStateException("The .env file cannot be read.");
    }
  }

  private static String unquote(String value) {
    if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
      return value.substring(1, value.length() - 1);
    }
    return value;
  }
}
