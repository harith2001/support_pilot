package com.supportpilot.mcp.identity;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class CustomerResolver {

  private final boolean dev;

  public CustomerResolver(Environment environment) {
    boolean active = false;
    for (String profile : environment.getActiveProfiles()) {
      if ("dev".equals(profile)) {
        active = true;
        break;
      }
    }
    this.dev = active;
  }

  public String require(String argument) {
    if (dev) {
      String header = InspectorCustomer.get();
      if (header != null && !header.isBlank()) {
        return header;
      }
    }
    if (argument == null || argument.isBlank()) {
      throw new IllegalStateException("The customer is missing.");
    }
    return argument;
  }
}
