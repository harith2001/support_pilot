package com.supportpilot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EnvFileTest {

  @TempDir Path dir;

  @Test
  void loadsAValueAndDoesNotOverrideAnExistingProperty() throws Exception {
    Path file = dir.resolve(".env");
    Files.writeString(file, """
        # comment
        SAMPLE_ENV_NEW=from-file
        "IGNORED
        SAMPLE_ENV_SET=from-file
        """);
    System.setProperty("SAMPLE_ENV_SET", "already-set");
    try {
      EnvFile.apply(file);
      assertEquals("from-file", System.getProperty("SAMPLE_ENV_NEW"));
      assertEquals("already-set", System.getProperty("SAMPLE_ENV_SET"));
    } finally {
      System.clearProperty("SAMPLE_ENV_NEW");
      System.clearProperty("SAMPLE_ENV_SET");
    }
    assertNull(System.getProperty("SAMPLE_ENV_NEW"));
  }
}
