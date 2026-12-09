package com.supportpilot.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.supportpilot.agent.approval.CanonicalJson;
import com.supportpilot.agent.memory.TurnContext;
import java.util.UUID;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;

@Component
public class SupportTools {

  private static final String NOT_FOUND = "{\"error\":\"NOT_FOUND\",\"message\":\"Ticket not found.\"}";

  private final CoreClient coreClient;
  private final ObjectMapper objectMapper;
  private final ThreadLocal<String> lastWriteArgs = new ThreadLocal<>();
  private final ThreadLocal<Boolean> lastWriteError = new ThreadLocal<>();

  public SupportTools(CoreClient coreClient, ObjectMapper objectMapper) {
    this.coreClient = coreClient;
    this.objectMapper = objectMapper;
  }

  @Tool(
      name = "get_fee_quote",
      description = "Use this tool when the customer asks for a price quote or a fee for a transfer. Do not use this tool for a past transaction. Do not pass a customer id.")
  public String getFeeQuote(FeeQuoteQuery query) {
    FeeQuoteQuery input = query == null ? new FeeQuoteQuery("", null, null) : query;
    ObjectNode body = objectMapper.createObjectNode();
    body.put("customerId", TurnContext.customerId());
    body.put("type", input.type());
    if (input.amount() != null) {
      body.put("amount", input.amount());
    }
    if (input.destinationCountry() != null && !input.destinationCountry().isBlank()) {
      body.put("destinationCountry", input.destinationCountry());
    }
    return coreClient.postJson("/api/v1/fees/quote", body).body();
  }

  @Tool(
      name = "get_ticket_status",
      description = "Use this tool when the customer asks for the status of a ticket. Do not use this tool to create a ticket. Do not pass a customer id.")
  public String getTicketStatus(TicketStatusQuery query) {
    String ticketId = query == null || query.ticketId() == null ? "" : query.ticketId();
    String path = "/api/v1/tickets/" + UriUtils.encodePathSegment(ticketId, java.nio.charset.StandardCharsets.UTF_8);
    CoreClient.HttpResult result = coreClient.getPath(path);
    if (result.status() >= 400) {
      return result.body();
    }
    String owner = customerId(result.body());
    if (owner != null && !owner.equals(TurnContext.customerId())) {
      return NOT_FOUND;
    }
    return result.body();
  }

  @Tool(
      name = "create_ticket",
      description = "Use this tool when the customer asks to create a support ticket. Do not use this tool to block a SIM or to dispute a charge. Do not pass a customer id.")
  public String createTicket(CreateTicketQuery query) {
    CreateTicketQuery input = query == null ? new CreateTicketQuery("", "", null) : query;
    String key = UUID.randomUUID().toString();
    ObjectNode body = objectMapper.createObjectNode();
    body.put("customerId", TurnContext.customerId());
    body.put("category", input.category());
    body.put("summary", input.summary());
    if (input.priority() != null && !input.priority().isBlank()) {
      body.put("priority", input.priority());
    }
    body.put("idempotencyKey", key);
    lastWriteArgs.set(CanonicalJson.json(body));
    CoreClient.HttpResult result = coreClient.postJson("/api/v1/tickets", body);
    lastWriteError.set(result.status() >= 400);
    return result.body();
  }

  @Tool(
      name = "block_sim",
      description = "Use this tool when the customer asks to block a SIM. Do not use this tool for a balance or a ticket. The customer must confirm this action.")
  public String blockSim(BlockSimQuery query) {
    throw new IllegalStateException("A callback must not block a SIM.");
  }

  @Tool(
      name = "raise_dispute",
      description = "Use this tool when the customer asks to dispute a charge. Do not use this tool for a balance or a SIM block. The customer must confirm this action.")
  public String raiseDispute(RaiseDisputeQuery query) {
    throw new IllegalStateException("A callback must not raise a dispute.");
  }

  public String consumeWriteArgs() {
    try {
      return lastWriteArgs.get();
    } finally {
      lastWriteArgs.remove();
    }
  }

  public boolean consumeWriteError() {
    try {
      return Boolean.TRUE.equals(lastWriteError.get());
    } finally {
      lastWriteError.remove();
    }
  }

  private String customerId(String body) {
    try {
      JsonNode node = objectMapper.readTree(body);
      JsonNode id = node.get("customerId");
      if (id == null || id.asText().isBlank()) {
        return null;
      }
      return id.asText();
    } catch (Exception ex) {
      return null;
    }
  }
}
