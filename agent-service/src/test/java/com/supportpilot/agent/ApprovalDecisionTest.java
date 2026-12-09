package com.supportpilot.agent;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.supportpilot.agent.approval.ApprovalService;
import com.supportpilot.agent.approval.CanonicalJson;
import com.supportpilot.agent.memory.MessageRepository;
import com.supportpilot.agent.memory.StoredMessage;
import com.supportpilot.agent.model.PersistingChatModel;
import com.supportpilot.agent.model.StubChatModel;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MvcResult;

class ApprovalDecisionTest extends AbstractAgentPostgresTest {

  private static final String SIM_ID = "22222222-2222-2222-2222-222222222002";

  @Autowired
  private JdbcClient jdbc;

  @Autowired
  private MessageRepository messages;

  @Autowired
  private ChatModel chatModel;

  @Test
  void confirmRunsStoredArgumentsOnceAndRejectDoesNotCallTheTool() throws Exception {
    armCore();
    String token = login("C-1002");
    UUID conversationId = chat(token, "block sim");
    assertNull(CORE.takeRequest(300, TimeUnit.MILLISECONDS));

    ApprovalRow row = approval(conversationId);
    assertEquals("PENDING", row.status);
    assertEquals("Block the SIM because the phone was lost.", row.summary);
    assertEquals(Duration.ofMinutes(5), Duration.between(row.createdAt, row.expiresAt));
    ObjectNode expected = objectMapper.createObjectNode();
    expected.put("customerId", "C-1002");
    expected.put("idempotencyKey", row.id.toString());
    expected.put("reason", "the phone was lost");
    String canonical = CanonicalJson.json(expected);
    assertFalse(canonical.contains(": "));
    assertFalse(canonical.contains(", "));
    assertEquals(CanonicalJson.sha256(canonical), row.hash);
    assertFalse(toolCalls(conversationId).contains("customerId"));
    assertFalse(toolCalls(conversationId).contains("idempotencyKey"));

    mockMvc.perform(post("/api/approvals/" + row.id + "/confirm")
            .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.approvalId").value(row.id.toString()))
        .andExpect(jsonPath("$.status").value("EXECUTED"))
        .andExpect(jsonPath("$.message").value("{\"status\":\"BLOCKED\",\"simId\":\"" + SIM_ID + "\"}"))
        .andExpect(jsonPath("$.citation").value(nullValue()));

    RecordedRequest sims = takeCoreRequest();
    assertEquals("GET", sims.getMethod());
    assertEquals("/api/v1/customers/C-1002/sims", pathOnly(sims));
    assertEquals("test-core-key", sims.getHeader("X-API-Key"));
    RecordedRequest block = takeCoreRequest();
    assertEquals("POST", block.getMethod());
    assertEquals("/api/v1/sims/" + SIM_ID + "/block", pathOnly(block));
    assertEquals("test-core-key", block.getHeader("X-API-Key"));
    var blockBody = objectMapper.readTree(block.getBody().readUtf8());
    assertEquals("C-1002", blockBody.get("customerId").asText());
    assertEquals("the phone was lost", blockBody.get("reason").asText());
    assertEquals(row.id.toString(), blockBody.get("idempotencyKey").asText());
    assertNull(CORE.takeRequest(300, TimeUnit.MILLISECONDS));

    List<StoredMessage> rows = messages.history(conversationId);
    assertEquals(List.of("USER", "ASSISTANT", "TOOL", "ASSISTANT"), rows.stream().map(StoredMessage::role).toList());
    assertEquals("call-block-sim", rows.get(2).toolCallId());
    assertEquals("{\"status\":\"BLOCKED\",\"simId\":\"" + SIM_ID + "\"}", rows.get(2).content());
    StubChatModel stub = (StubChatModel) ((PersistingChatModel) chatModel).delegate();
    assertTrue(stub.lastPrompt().getInstructions().get(stub.lastPrompt().getInstructions().size() - 1)
        instanceof ToolResponseMessage tool
        && tool.getResponses().get(0).id().equals("call-block-sim"));

    mockMvc.perform(post("/api/approvals/" + row.id + "/confirm")
            .header("Authorization", "Bearer " + token))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value("APPROVAL_USED"))
        .andExpect(jsonPath("$.message").value("The approval is already decided."));
    assertNull(CORE.takeRequest(300, TimeUnit.MILLISECONDS));
    assertEquals("EXECUTED", approval(conversationId).status);
  }

  @Test
  void rejectStoresTheDeclineAndDoesNotCallTheTool() throws Exception {
    armCore();
    String token = login("C-1002");
    UUID conversationId = chat(token, "block sim");
    ApprovalRow row = approval(conversationId);
    mockMvc.perform(post("/api/approvals/" + row.id + "/reject")
            .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REJECTED"))
        .andExpect(jsonPath("$.message").value(ApprovalService.DECLINED))
        .andExpect(jsonPath("$.citation").value(nullValue()));
    assertNull(CORE.takeRequest(300, TimeUnit.MILLISECONDS));
    List<StoredMessage> rows = messages.history(conversationId);
    assertEquals(List.of("USER", "ASSISTANT", "TOOL", "ASSISTANT"), rows.stream().map(StoredMessage::role).toList());
    assertEquals(ApprovalService.DECLINED, rows.get(2).content());
    assertEquals("call-block-sim", rows.get(2).toolCallId());
    assertEquals("REJECTED", approval(conversationId).status);
    Integer audits = jdbc.sql("""
            SELECT COUNT(*) FROM agent.audit_log
            WHERE approval_id = :id AND result = 'REJECTED'
            """)
        .param("id", row.id)
        .query((rs, index) -> rs.getInt(1))
        .single();
    assertEquals(1, audits);
  }

  @Test
  void changedHashDoesNotExecute() throws Exception {
    armCore();
    String token = login("C-1002");
    UUID conversationId = chat(token, "block sim");
    ApprovalRow row = approval(conversationId);
    jdbc.sql("UPDATE agent.approvals SET args_hash = :hash WHERE id = :id")
        .param("hash", "b".repeat(64))
        .param("id", row.id)
        .update();
    mockMvc.perform(post("/api/approvals/" + row.id + "/confirm")
            .header("Authorization", "Bearer " + token))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value("APPROVAL_HASH"))
        .andExpect(jsonPath("$.message").value("The approval arguments do not match."));
    assertEquals("PENDING", approval(conversationId).status);
    assertNull(CORE.takeRequest(300, TimeUnit.MILLISECONDS));
  }

  @Test
  void twoSimsDoNotExecuteAndAuditError() throws Exception {
    CORE.setDispatcher(new Dispatcher() {
      @Override
      public MockResponse dispatch(RecordedRequest request) {
        String path = request.getPath() == null ? "" : request.getPath();
        if (path.contains("/block")) {
          return new MockResponse().setResponseCode(500).setBody("The block endpoint was called.");
        }
        if (path.contains("/sims") && "GET".equals(request.getMethod())) {
          return json("[{\"id\":\"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1\"},{\"id\":\"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa2\"}]");
        }
        return new MockResponse().setResponseCode(404);
      }
    });
    String token = login("C-1002");
    UUID conversationId = chat(token, "block sim");
    ApprovalRow row = approval(conversationId);
    mockMvc.perform(post("/api/approvals/" + row.id + "/confirm")
            .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPROVED"))
        .andExpect(jsonPath("$.message").value(
            "{\"error\":\"SIM_NOT_FOUND\",\"message\":\"The customer has no single SIM.\"}"));
    RecordedRequest sims = takeCoreRequest();
    assertEquals("GET", sims.getMethod());
    assertTrue(pathOnly(sims).endsWith("/sims"));
    assertNull(CORE.takeRequest(300, TimeUnit.MILLISECONDS));
    assertEquals("APPROVED", approval(conversationId).status);
    assertEquals("ERROR", jdbc.sql("SELECT result FROM agent.audit_log WHERE approval_id = :id")
        .param("id", row.id)
        .query((rs, index) -> rs.getString(1))
        .single());
    mockMvc.perform(post("/api/approvals/" + row.id + "/confirm")
            .header("Authorization", "Bearer " + token))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value("APPROVAL_USED"));
    assertNull(CORE.takeRequest(300, TimeUnit.MILLISECONDS));
  }

  @Test
  void confirmWithoutJwtReturns401() throws Exception {
    String token = login("C-1002");
    UUID conversationId = chat(token, "block sim");
    ApprovalRow row = approval(conversationId);
    mockMvc.perform(post("/api/approvals/" + row.id + "/confirm"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    assertNull(CORE.takeRequest(300, TimeUnit.MILLISECONDS));
  }

  private UUID chat(String token, String message) throws Exception {
    MvcResult async = mockMvc.perform(post("/api/chat")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":\"" + message + "\"}"))
        .andExpect(request().asyncStarted())
        .andReturn();
    MvcResult result = mockMvc.perform(asyncDispatch(async)).andExpect(status().isOk()).andReturn();
    return UUID.fromString(result.getResponse().getHeader("X-Conversation-Id"));
  }

  private void armCore() {
    CORE.setDispatcher(new Dispatcher() {
      @Override
      public MockResponse dispatch(RecordedRequest request) {
        String path = request.getPath() == null ? "" : request.getPath();
        if (path.contains("/sims") && "GET".equals(request.getMethod())) {
          return json("[{\"id\":\"" + SIM_ID + "\",\"customerId\":\"C-1002\",\"status\":\"ACTIVE\"}]");
        }
        if (path.contains("/block") && "POST".equals(request.getMethod())) {
          return json("{\"status\":\"BLOCKED\",\"simId\":\"" + SIM_ID + "\"}");
        }
        return new MockResponse().setResponseCode(404);
      }
    });
  }

  private String toolCalls(UUID conversationId) {
    return jdbc.sql("""
            SELECT tool_calls_json::text FROM agent.messages
            WHERE conversation_id = :id AND role = 'ASSISTANT' AND tool_calls_json IS NOT NULL
            """)
        .param("id", conversationId)
        .query((rs, row) -> rs.getString(1))
        .single();
  }

  private ApprovalRow approval(UUID conversationId) {
    return jdbc.sql("""
            SELECT id, summary, status, args_hash, expires_at, created_at
            FROM agent.approvals
            WHERE conversation_id = :id
            """)
        .param("id", conversationId)
        .query((rs, row) -> new ApprovalRow(
            rs.getObject("id", UUID.class),
            rs.getString("summary"),
            rs.getString("status"),
            rs.getString("args_hash").trim(),
            rs.getObject("expires_at", java.time.OffsetDateTime.class).toInstant(),
            rs.getObject("created_at", java.time.OffsetDateTime.class).toInstant()))
        .single();
  }

  private static MockResponse json(String body) {
    return new MockResponse().setResponseCode(200).addHeader("Content-Type", "application/json").setBody(body);
  }

  private record ApprovalRow(UUID id, String summary, String status, String hash, Instant expiresAt, Instant createdAt) {}
}
