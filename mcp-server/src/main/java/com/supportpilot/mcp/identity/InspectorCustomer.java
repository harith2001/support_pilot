package com.supportpilot.mcp.identity;

public final class InspectorCustomer {

  private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

  private InspectorCustomer() {}

  public static void set(String customerId) {
    CURRENT.set(customerId);
  }

  public static String get() {
    return CURRENT.get();
  }

  public static void clear() {
    CURRENT.remove();
  }
}
