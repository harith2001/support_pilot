package com.supportpilot.agent.memory;

import java.util.UUID;

public final class TurnContext {

  public record State(String customerId, UUID conversationId) {}

  private static final ThreadLocal<State> CURRENT = new ThreadLocal<>();

  private TurnContext() {}

  public static void set(String customerId, UUID conversationId) {
    CURRENT.set(new State(customerId, conversationId));
  }

  public static boolean isEmpty() {
    return CURRENT.get() == null;
  }

  public static String customerId() {
    State state = CURRENT.get();
    if (state == null || state.customerId() == null || state.customerId().isBlank()) {
      throw new IllegalStateException("The customer is missing.");
    }
    return state.customerId();
  }

  public static UUID conversationId() {
    State state = CURRENT.get();
    if (state == null || state.conversationId() == null) {
      throw new IllegalStateException("The conversation is missing.");
    }
    return state.conversationId();
  }

  public static void clear() {
    CURRENT.remove();
  }
}
