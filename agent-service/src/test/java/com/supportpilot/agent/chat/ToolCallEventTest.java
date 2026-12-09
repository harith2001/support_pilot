package com.supportpilot.agent.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ToolCallEventTest {

  @Test
  void payloadHasNameAndRunningStatusAndNoArguments() throws Exception {
    JsonNode node = new ObjectMapper().readTree(SseChatWriter.toolPayload("list_transactions"));
    Set<String> names = new HashSet<>();
    node.fieldNames().forEachRemaining(names::add);
    assertEquals(Set.of("name", "status"), names);
    assertEquals("list_transactions", node.get("name").asText());
    assertEquals("running", node.get("status").asText());
    assertFalse(node.has("arguments"));
  }
}
