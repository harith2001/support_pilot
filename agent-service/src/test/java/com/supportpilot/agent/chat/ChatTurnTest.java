package com.supportpilot.agent.chat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ChatTurnTest {

  @Test
  void secondStartFailsUntilEnd() {
    UUID id = UUID.randomUUID();
    assertTrue(ChatTurns.start(id));
    assertFalse(ChatTurns.start(id));
    ChatTurns.end(id);
    assertTrue(ChatTurns.start(id));
    ChatTurns.end(id);
  }
}
