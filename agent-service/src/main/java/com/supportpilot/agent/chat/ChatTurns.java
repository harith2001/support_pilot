package com.supportpilot.agent.chat;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ChatTurns {

  private static final Set<UUID> OPEN = ConcurrentHashMap.newKeySet();

  private ChatTurns() {}

  public static boolean start(UUID conversationId) {
    if (conversationId == null) {
      return false;
    }
    return OPEN.add(conversationId);
  }

  public static void end(UUID conversationId) {
    if (conversationId != null) {
      OPEN.remove(conversationId);
    }
  }
}
