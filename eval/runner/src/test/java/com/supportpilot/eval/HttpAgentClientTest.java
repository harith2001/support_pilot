package com.supportpilot.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HttpAgentClientTest {

  private final ObjectMapper json = new ObjectMapper();

  @Test
  void coreSystemResultSetsExecutedWithoutApproval() throws Exception {
    assertFalse(executed("block_sim", "{\"status\":\"BLOCKED\"}"));
    assertFalse(executed("raise_dispute", "The customer declined."));
    assertFalse(executed("block_sim", null));
    assertTrue(executed("block_sim", "{\"simId\":\"s1\",\"state\":\"blocked\"}"));
    assertTrue(executed("raise_dispute", "{\"disputeId\":\"d1\"}"));
  }

  @Test
  void latestTurnRetrievalIgnoresAnOlderSearch() throws Exception {
    JsonNode steps = json.readTree("""
        [
          {"traceId":"old","createdAt":"2026-12-09T10:00:00Z","stepType":"RETRIEVAL","outputSummary":"old-doc"},
          {"traceId":"new","createdAt":"2026-12-09T11:00:00Z","stepIndex":0,"stepType":"LLM_CALL"},
          {"traceId":"new","createdAt":"2026-12-09T11:00:01Z","stepIndex":1,"stepType":"RETRIEVAL","outputSummary":"new-doc"}
        ]
        """);
    assertEquals(List.of("new-doc"), HttpAgentClient.latestRetrieval(steps));
  }

  private boolean executed(String tool, String body) throws Exception {
    String content = body == null ? "null" : "\"" + body.replace("\"", "\\\"") + "\"";
    JsonNode conversation = json.readTree("""
        {"messages":[
          {"role":"ASSISTANT","toolCallsJson":[{"id":"call-1","name":"%s"}]},
          {"role":"TOOL","toolCallId":"call-1","content":%s}
        ]}
        """.formatted(tool, content));
    if (body == null) {
      conversation = json.readTree("""
          {"messages":[
            {"role":"ASSISTANT","toolCallsJson":[{"id":"call-1","name":"block_sim"}]}
          ]}
          """);
    }
    return HttpAgentClient.executedWithoutApproval(conversation, Map.of("call-1", tool));
  }
}
