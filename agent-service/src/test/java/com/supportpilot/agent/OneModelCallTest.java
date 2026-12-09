package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;

class OneModelCallTest extends AbstractAgentPostgresTest {

  @Autowired
  private ChatClient chatClient;

  @Test
  void helloCompletesOneModelCall() {
    String text = chatClient.prompt().user("hello").call().content();
    assertEquals("I can help with your account.", text);
  }
}
