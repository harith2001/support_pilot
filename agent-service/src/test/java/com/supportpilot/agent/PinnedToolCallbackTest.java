package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.agent.memory.TurnContext;
import com.supportpilot.agent.tool.IdempotencyOverride;
import com.supportpilot.agent.tool.PinnedToolCallback;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class PinnedToolCallbackTest {

  private static final String SCHEMA = """
      {"type":"object","properties":{"customerId":{"type":"string"},"idempotencyKey":{"type":"string"},"reason":{"type":"string"}},"required":["customerId","idempotencyKey","reason"]}
      """;

  private final ObjectMapper objectMapper = new ObjectMapper();

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
    IdempotencyOverride.clear();
    TurnContext.clear();
  }

  @Test
  void schemaHidesPinnedFieldsAndTheCallUsesTheJwtCustomer() throws Exception {
    Fake delegate = new Fake("block_sim");
    PinnedToolCallback pinned = new PinnedToolCallback(delegate, "block_sim", objectMapper);
    String schema = pinned.getToolDefinition().inputSchema();
    assertFalse(schema.contains("customerId"));
    assertFalse(schema.contains("idempotencyKey"));
    assertTrue(schema.contains("reason"));

    SecurityContextHolder.getContext().setAuthentication(
        UsernamePasswordAuthenticationToken.authenticated("C-1002", "n/a", java.util.List.of()));
    String approvalId = "cccccccc-cccc-cccc-cccc-cccccccccccc";
    IdempotencyOverride.set(approvalId);
    pinned.call("{\"customerId\":\"C-1001\",\"idempotencyKey\":\"model-key\",\"reason\":\"lost\"}");
    var sent = objectMapper.readTree(delegate.seen.get());
    assertEquals("C-1002", sent.get("customerId").asText());
    assertEquals(approvalId, sent.get("idempotencyKey").asText());
    assertEquals("lost", sent.get("reason").asText());
    assertFalse(delegate.seen.get().contains("model-key"));
    assertFalse(delegate.seen.get().contains("C-1001"));
  }

  @Test
  void directCallUsesTurnContextWhenTheJwtIsAbsent() throws Exception {
    Fake delegate = new Fake("get_account_summary");
    PinnedToolCallback pinned = new PinnedToolCallback(delegate, "get_account_summary", objectMapper);
    TurnContext.set("C-1002", UUID.randomUUID());
    pinned.call("{\"customerId\":\"C-1001\"}");
    assertEquals("C-1002", objectMapper.readTree(delegate.seen.get()).get("customerId").asText());
    assertFalse(delegate.seen.get().contains("idempotencyKey"));
  }

  @Test
  void createTicketSetsANewIdempotencyKeyWithoutAnOverride() throws Exception {
    Fake delegate = new Fake("create_ticket");
    PinnedToolCallback pinned = new PinnedToolCallback(delegate, "create_ticket", objectMapper);
    String schema = pinned.getToolDefinition().inputSchema();
    assertFalse(schema.contains("customerId"));
    assertFalse(schema.contains("idempotencyKey"));
    TurnContext.set("C-1002", UUID.randomUUID());
    pinned.call("{\"category\":\"GENERAL\",\"idempotencyKey\":\"model-key\"}");
    String first = objectMapper.readTree(delegate.seen.get()).get("idempotencyKey").asText();
    UUID.fromString(first);
    assertNotEquals("model-key", first);
    pinned.call("{\"category\":\"GENERAL\",\"idempotencyKey\":\"model-key\"}");
    String second = objectMapper.readTree(delegate.seen.get()).get("idempotencyKey").asText();
    UUID.fromString(second);
    assertNotEquals(first, second);
    assertNotEquals("model-key", second);
  }

  @Test
  void blockSimDoesNotCallTheDelegateWhenTheOverrideIsEmpty() {
    Fake delegate = new Fake("block_sim");
    PinnedToolCallback pinned = new PinnedToolCallback(delegate, "block_sim", objectMapper);
    SecurityContextHolder.getContext().setAuthentication(
        UsernamePasswordAuthenticationToken.authenticated("C-1002", "n/a", java.util.List.of()));
    assertThrows(IllegalStateException.class, () -> pinned.call("{\"reason\":\"lost\",\"idempotencyKey\":\"model-key\"}"));
    assertEquals(0, delegate.calls.get());
  }

  private static final class Fake implements ToolCallback {
    private final String name;
    private final AtomicReference<String> seen = new AtomicReference<>();
    private final AtomicInteger calls = new AtomicInteger();

    private Fake(String name) {
      this.name = name;
    }

    @Override
    public ToolDefinition getToolDefinition() {
      return DefaultToolDefinition.builder()
          .name(name)
          .description("Use this tool when the test runs.")
          .inputSchema(SCHEMA)
          .build();
    }

    @Override
    public ToolMetadata getToolMetadata() {
      return ToolMetadata.builder().build();
    }

    @Override
    public String call(String toolInput) {
      calls.incrementAndGet();
      seen.set(toolInput);
      return "ok";
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
      return call(toolInput);
    }
  }
}
