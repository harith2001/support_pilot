package com.supportpilot.agent.auth;

import java.util.Set;

public final class DemoCustomers {

  private static final Set<String> IDS = Set.of("C-1001", "C-1002", "C-1003", "C-1004", "C-1005");

  private DemoCustomers() {}

  public static boolean seeded(String id) {
    return id != null && IDS.contains(id);
  }
}
