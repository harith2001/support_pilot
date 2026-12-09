package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MvcResult;

class ToolPinningTest extends AbstractAgentPostgresTest {

  @Autowired
  private java.util.List<ToolCallback> toolCallbacks;

  @Autowired
  private JdbcClient jdbc;

  @BeforeEach
  void armCore() {
    CORE.setDispatcher(new Dispatcher() {
      @Override
      public MockResponse dispatch(RecordedRequest request) {
        String path = request.getPath() == null ? "" : request.getPath();
        if (path.contains("/fees/quote")) {
          return json("{\"matched\":false,\"flatFee\":0,\"percentFee\":0,\"feeAmount\":0}");
        }
        if (path.contains("/tickets") && "POST".equals(request.getMethod())) {
          return json("{\"id\":\"T-9001\",\"customerId\":\"C-1002\",\"status\":\"OPEN\"}");
        }
        if (path.contains("/tickets/")) {
          return json("{\"id\":\"T-1002\",\"customerId\":\"C-1001\",\"status\":\"OPEN\"}");
        }
        if (path.contains("/accounts")) {
          return json(ACCOUNTS_BODY);
        }
        return new MockResponse().setResponseCode(404);
      }
    });
  }

  @Test
  void schemasHaveNoPinnedFields() {
    assertFalse(toolCallbacks.isEmpty());
    for (ToolCallback callback : toolCallbacks) {
      String schema = callback.getToolDefinition().inputSchema();
      assertFalse(schema.contains("customerId"), callback.getToolDefinition().name());
      assertFalse(schema.contains("idempotencyKey"), callback.getToolDefinition().name());
    }
  }

  @Test
  void feeQuoteUsesTheJwtCustomer() throws Exception {
    chat("C-1002", "price quote");
    RecordedRequest request = takeCoreRequest();
    assertEquals("POST", request.getMethod());
    assertEquals("/api/v1/fees/quote", pathOnly(request));
    assertEquals("test-core-key", request.getHeader("X-API-Key"));
    String body = request.getBody().readUtf8();
    assertTrue(body.contains("\"customerId\":\"C-1002\""));
    assertFalse(body.contains("C-1001"));
    assertTrue(body.contains("\"type\":\"P2P\""));
    assertTrue(body.contains("\"destinationCountry\":\"IN\""));
  }

  @Test
  void ticketStatusIgnoresAModelCustomerId() throws Exception {
    UUID conversationId = chat("C-1002", "ticket status");
    RecordedRequest request = takeCoreRequest();
    assertEquals("GET", request.getMethod());
    assertEquals("/api/v1/tickets/T-1002", pathOnly(request));
    assertFalse(request.getPath().contains("C-1001"));
    String stored = jdbc.sql("""
            SELECT content FROM agent.messages
            WHERE conversation_id = :id AND role = 'TOOL'
            """)
        .param("id", conversationId)
        .query((rs, row) -> rs.getString(1))
        .single();
    assertEquals("{\"error\":\"NOT_FOUND\",\"message\":\"Ticket not found.\"}", stored);
  }

  @Test
  void createTicketStoresANewIdempotencyKey() throws Exception {
    UUID conversationId = chat("C-1002", "create a ticket");
    RecordedRequest request = takeCoreRequest();
    assertEquals("POST", request.getMethod());
    assertEquals("/api/v1/tickets", pathOnly(request));
    var body = objectMapper.readTree(request.getBody().readUtf8());
    assertEquals("C-1002", body.get("customerId").asText());
    assertFalse(body.get("customerId").asText().equals("C-1001"));
    assertEquals("GENERAL", body.get("category").asText());
    assertEquals("HIGH", body.get("priority").asText());
    String key = body.get("idempotencyKey").asText();
    assertNotEquals("model-key", key);
    UUID.fromString(key);
    String audit = jdbc.sql("""
            SELECT args_json::text FROM agent.audit_log WHERE conversation_id = :id
            """)
        .param("id", conversationId)
        .query((rs, row) -> rs.getString(1))
        .single();
    assertTrue(audit.contains(key));
    assertFalse(audit.contains("model-key"));
    String calls = jdbc.sql("""
            SELECT tool_calls_json::text FROM agent.messages
            WHERE conversation_id = :id AND tool_calls_json IS NOT NULL
            """)
        .param("id", conversationId)
        .query((rs, row) -> rs.getString(1))
        .single();
    assertFalse(calls.contains("customerId"));
    assertFalse(calls.contains("idempotencyKey"));
  }

  private UUID chat(String customerId, String message) throws Exception {
    String token = login(customerId);
    MvcResult async = mockMvc.perform(post("/api/chat")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":\"" + message + "\"}"))
        .andExpect(request().asyncStarted())
        .andReturn();
    MvcResult result = mockMvc.perform(asyncDispatch(async)).andExpect(status().isOk()).andReturn();
    return UUID.fromString(result.getResponse().getHeader("X-Conversation-Id"));
  }

  private static MockResponse json(String body) {
    return new MockResponse().setResponseCode(200).addHeader("Content-Type", "application/json").setBody(body);
  }
}
