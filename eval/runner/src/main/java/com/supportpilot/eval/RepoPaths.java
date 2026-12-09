package com.supportpilot.eval;

import java.nio.file.Files;
import java.nio.file.Path;

public final class RepoPaths {

  private RepoPaths() {}

  public static Path root() {
    Path dir = Path.of("").toAbsolutePath().normalize();
    for (int hop = 0; hop < 6 && dir != null; hop++) {
      if (Files.isDirectory(dir.resolve("eval").resolve("cases"))) {
        return dir;
      }
      dir = dir.getParent();
    }
    throw new IllegalStateException("The eval cases are missing.");
  }
}
