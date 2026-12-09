package com.supportpilot.mcp.tool;

import java.util.UUID;

public final class IdempotencyKeys {

  private IdempotencyKeys() {}

  public static String resolve(String supplied) {
    if (supplied != null && !supplied.isBlank()) {
      return UUID.fromString(supplied.trim()).toString();
    }
    return UUID.randomUUID().toString();
  }
}
