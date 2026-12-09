package com.supportpilot.agent.tool;

public final class IdempotencyOverride {

  private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

  private IdempotencyOverride() {}

  public static void set(String key) {
    CURRENT.set(key);
  }

  public static String get() {
    return CURRENT.get();
  }

  public static void clear() {
    CURRENT.remove();
  }
}
