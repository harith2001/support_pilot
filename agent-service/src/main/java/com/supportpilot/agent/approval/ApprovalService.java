package com.supportpilot.agent.approval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.supportpilot.agent.audit.AuditRepository;
import com.supportpilot.agent.chat.ChatResult.ApprovalNotice;
import com.supportpilot.agent.chat.ChatService;
import com.supportpilot.agent.chat.ToolLoop;
import com.supportpilot.agent.memory.MessageRepository;
import com.supportpilot.agent.observability.TraceRecorder;
import com.supportpilot.agent.tool.IdempotencyOverride;
import com.supportpilot.agent.tool.McpToolGateway;
import com.supportpilot.agent.web.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

@Service
public class ApprovalService {

  public static final String DECLINED = "The customer declined.";

  private final ApprovalRepository approvals;
  private final AuditRepository audits;
  private final MessageRepository messages;
  private final McpToolGateway gateway;
  private final ObjectMapper objectMapper;
  private final ToolLoop toolLoop;
  private final TraceRecorder traces;

  public ApprovalService(
      ApprovalRepository approvals,
      AuditRepository audits,
      MessageRepository messages,
      McpToolGateway gateway,
      ObjectMapper objectMapper,
      @Lazy ToolLoop toolLoop,
      TraceRecorder traces) {
    this.approvals = approvals;
    this.audits = audits;
    this.messages = messages;
    this.gateway = gateway;
    this.objectMapper = objectMapper;
    this.toolLoop = toolLoop;
    this.traces = traces;
  }

  public ApprovalNotice pending(UUID conversationId, String customerId, String tool, String toolCallId, JsonNode modelArgs) {
    UUID id = UUID.randomUUID();
    Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    Instant expiresAt = createdAt.plus(Duration.ofMinutes(5));
    ObjectNode pinned = objectMapper.createObjectNode();
    pinned.put("customerId", customerId);
    pinned.put("idempotencyKey", id.toString());
    String summary;
    if ("block_sim".equals(tool)) {
      String reason = modelArgs.path("reason").asText();
      pinned.put("reason", reason);
      summary = "Block the SIM because " + reason + ".";
    } else if ("raise_dispute".equals(tool)) {
      String reason = modelArgs.path("reason").asText();
      String transactionId = modelArgs.path("transactionId").asText();
      pinned.put("reason", reason);
      pinned.put("transactionId", transactionId);
      summary = "Raise a dispute for transaction " + transactionId + " because " + reason + ".";
    } else {
      throw new IllegalStateException("The tool is not a high-risk tool.");
    }
    String canonical = CanonicalJson.json(pinned);
    approvals.insert(new ApprovalRow(
        id,
        conversationId,
        customerId,
        tool,
        toolCallId,
        canonical,
        CanonicalJson.sha256(canonical),
        summary,
        "PENDING",
        expiresAt,
        null,
        createdAt));
    traces.approval(tool, summary, "PENDING");
    return new ApprovalNotice(id, tool, summary, expiresAt);
  }

  public ApprovalResponse confirm(UUID id, String customerId) {
    ApprovalRow row = loadOwned(id, customerId);
    JsonNode args = verifiedArgs(row);
    Instant now = Instant.now();
    if (approvals.claim(id, customerId, now) == 0) {
      throw lostClaim(id);
    }
    IdempotencyOverride.set(args.path("idempotencyKey").asText());
    try {
      long start = System.nanoTime();
      Outcome outcome = execute(row.toolName(), args);
      recordConfirmedTool(row, args, outcome, start);
      messages.insertTool(row.conversationId(), outcome.body(), row.toolCallId());
      audits.insert(
          row.conversationId(),
          customerId,
          row.toolName().toUpperCase(Locale.ROOT),
          CanonicalJson.json(args),
          id,
          outcome.error() ? "ERROR" : "OK");
      String text = toolLoop.speakOnce(row.conversationId(), customerId);
      messages.insertAssistant(row.conversationId(), blankToNull(text));
      String status = "APPROVED";
      if (!outcome.error()) {
        approvals.markExecuted(id);
        status = "EXECUTED";
      }
      return new ApprovalResponse(id, status, text == null ? "" : text, ChatService.citationFor(text));
    } finally {
      IdempotencyOverride.clear();
    }
  }

  public ApprovalResponse reject(UUID id, String customerId) {
    ApprovalRow row = loadOwned(id, customerId);
    JsonNode args = verifiedArgs(row);
    if (approvals.reject(id, customerId, Instant.now()) == 0) {
      throw lostClaim(id);
    }
    messages.insertTool(row.conversationId(), DECLINED, row.toolCallId());
    audits.insert(
        row.conversationId(),
        customerId,
        row.toolName().toUpperCase(Locale.ROOT),
        CanonicalJson.json(args),
        id,
        "REJECTED");
    String text = toolLoop.speakOnce(row.conversationId(), customerId);
    messages.insertAssistant(row.conversationId(), blankToNull(text));
    return new ApprovalResponse(id, "REJECTED", text == null ? "" : text, ChatService.citationFor(text));
  }

  private ApprovalRow loadOwned(UUID id, String customerId) {
    ApprovalRow row = approvals.find(id).orElseThrow(() -> ApiException.notFound("Approval not found."));
    if (!customerId.equals(row.customerId())) {
      throw ApiException.notFound("Approval not found.");
    }
    return row;
  }

  private JsonNode verifiedArgs(ApprovalRow row) {
    JsonNode args = readArgs(row);
    if (!CanonicalJson.hash(args).equals(row.argsHash())) {
      throw ApiException.conflict("APPROVAL_HASH", "The approval arguments do not match.");
    }
    if ("PENDING".equals(row.status()) && !row.expiresAt().isAfter(Instant.now())) {
      approvals.markExpired(row.id(), Instant.now());
      throw ApiException.conflict("APPROVAL_EXPIRED", "The approval has expired.");
    }
    if (!"PENDING".equals(row.status())) {
      throw ApiException.conflict("APPROVAL_USED", "The approval is already decided.");
    }
    return args;
  }

  private ApiException lostClaim(UUID id) {
    ApprovalRow current = approvals.find(id).orElseThrow(() -> ApiException.notFound("Approval not found."));
    if ("EXPIRED".equals(current.status())
        || ("PENDING".equals(current.status()) && !current.expiresAt().isAfter(Instant.now()))) {
      if ("PENDING".equals(current.status())) {
        approvals.markExpired(id, Instant.now());
      }
      return ApiException.conflict("APPROVAL_EXPIRED", "The approval has expired.");
    }
    return ApiException.conflict("APPROVAL_USED", "The approval is already decided.");
  }

  private void recordConfirmedTool(ApprovalRow row, JsonNode args, Outcome outcome, long start) {
    int latency = (int) Math.min(Integer.MAX_VALUE, (System.nanoTime() - start) / 1_000_000L);
    traces.begin(row.conversationId());
    try {
      traces.tool(
          row.toolName(),
          CanonicalJson.json(args),
          outcome.body(),
          latency,
          outcome.ran() ? "OK" : "ERROR");
    } finally {
      traces.end();
    }
  }

  private Outcome execute(String tool, JsonNode args) {
    if (!"block_sim".equals(tool) && !"raise_dispute".equals(tool)) {
      return new Outcome("{\"error\":\"TOOL_ERROR\",\"message\":\"The tool is not approved.\"}", true, false);
    }
    try {
      String body = gateway.call(tool, objectMapper.writeValueAsString(args));
      return new Outcome(body, errorBody(body), true);
    } catch (Exception ex) {
      return new Outcome("{\"error\":\"TOOL_ERROR\",\"message\":\"The tool call failed.\"}", true, false);
    }
  }

  private JsonNode readArgs(ApprovalRow row) {
    try {
      return objectMapper.readTree(row.argsJson());
    } catch (Exception ex) {
      throw ApiException.conflict("APPROVAL_HASH", "The approval arguments do not match.");
    }
  }

  private boolean errorBody(String body) {
    try {
      JsonNode node = objectMapper.readTree(body);
      return node.isObject() && node.hasNonNull("error");
    } catch (Exception ex) {
      return true;
    }
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }

  private record Outcome(String body, boolean error, boolean ran) {}
}
