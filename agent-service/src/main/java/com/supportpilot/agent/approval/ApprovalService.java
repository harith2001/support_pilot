package com.supportpilot.agent.approval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.supportpilot.agent.audit.AuditRepository;
import com.supportpilot.agent.chat.ChatResult.ApprovalNotice;
import com.supportpilot.agent.chat.ChatService;
import com.supportpilot.agent.chat.ToolLoop;
import com.supportpilot.agent.memory.MessageRepository;
import com.supportpilot.agent.tool.CoreClient;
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
  private static final String SIM_NOT_FOUND =
      "{\"error\":\"SIM_NOT_FOUND\",\"message\":\"The customer has no single SIM.\"}";

  private final ApprovalRepository approvals;
  private final AuditRepository audits;
  private final MessageRepository messages;
  private final CoreClient coreClient;
  private final ObjectMapper objectMapper;
  private final ToolLoop toolLoop;

  public ApprovalService(
      ApprovalRepository approvals,
      AuditRepository audits,
      MessageRepository messages,
      CoreClient coreClient,
      ObjectMapper objectMapper,
      @Lazy ToolLoop toolLoop) {
    this.approvals = approvals;
    this.audits = audits;
    this.messages = messages;
    this.coreClient = coreClient;
    this.objectMapper = objectMapper;
    this.toolLoop = toolLoop;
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
    return new ApprovalNotice(id, tool, summary, expiresAt);
  }

  public ApprovalResponse confirm(UUID id, String customerId) {
    ApprovalRow row = loadOwned(id, customerId);
    JsonNode args = verifiedArgs(row);
    Instant now = Instant.now();
    if (approvals.claim(id, customerId, now) == 0) {
      throw lostClaim(id);
    }
    Outcome outcome = execute(row.toolName(), args);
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

  private Outcome execute(String tool, JsonNode args) {
    if ("block_sim".equals(tool)) {
      return blockSim(args);
    }
    if ("raise_dispute".equals(tool)) {
      return raiseDispute(args);
    }
    return new Outcome("{\"error\":\"TOOL_ERROR\",\"message\":\"The tool is not approved.\"}", true);
  }

  private Outcome blockSim(JsonNode args) {
    String customerId = args.path("customerId").asText();
    CoreClient.HttpResult listed = coreClient.getPath("/api/v1/customers/" + customerId + "/sims");
    if (listed.status() >= 400) {
      return new Outcome(listed.body(), true);
    }
    JsonNode sims = readTree(listed.body());
    if (!sims.isArray() || sims.size() != 1 || sims.get(0).path("id").asText().isBlank()) {
      return new Outcome(SIM_NOT_FOUND, true);
    }
    ObjectNode body = objectMapper.createObjectNode();
    body.put("customerId", customerId);
    body.put("reason", args.path("reason").asText());
    body.put("idempotencyKey", args.path("idempotencyKey").asText());
    CoreClient.HttpResult blocked = coreClient.postJson("/api/v1/sims/" + sims.get(0).path("id").asText() + "/block", body);
    return new Outcome(blocked.body(), blocked.status() >= 400);
  }

  private Outcome raiseDispute(JsonNode args) {
    ObjectNode body = objectMapper.createObjectNode();
    body.put("customerId", args.path("customerId").asText());
    body.put("transactionId", args.path("transactionId").asText());
    body.put("reason", args.path("reason").asText());
    body.put("idempotencyKey", args.path("idempotencyKey").asText());
    CoreClient.HttpResult result = coreClient.postJson("/api/v1/disputes", body);
    return new Outcome(result.body(), result.status() >= 400);
  }

  private JsonNode readArgs(ApprovalRow row) {
    try {
      return objectMapper.readTree(row.argsJson());
    } catch (Exception ex) {
      throw ApiException.conflict("APPROVAL_HASH", "The approval arguments do not match.");
    }
  }

  private JsonNode readTree(String body) {
    try {
      return objectMapper.readTree(body);
    } catch (Exception ex) {
      return objectMapper.createObjectNode();
    }
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }

  private record Outcome(String body, boolean error) {}
}
