package com.supportpilot.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.supportpilot.agent.approval.CanonicalJson;
import com.supportpilot.agent.memory.TurnContext;
import org.springframework.stereotype.Component;

@Component
public class SupportTools {

  private final McpToolGateway gateway;
  private final ObjectMapper objectMapper;
  private final ThreadLocal<String> lastWriteArgs = new ThreadLocal<>();
  private final ThreadLocal<Boolean> lastWriteError = new ThreadLocal<>();

  public SupportTools(McpToolGateway gateway, ObjectMapper objectMapper) {
    this.gateway = gateway;
    this.objectMapper = objectMapper;
  }

  public String getFeeQuote(FeeQuoteQuery query) {
    FeeQuoteQuery input = query == null ? new FeeQuoteQuery("", null, null) : query;
    ObjectNode args = objectMapper.createObjectNode();
    args.put("type", input.type());
    if (input.amount() != null) {
      args.put("amount", input.amount());
    }
    if (input.destinationCountry() != null && !input.destinationCountry().isBlank()) {
      args.put("destinationCountry", input.destinationCountry());
    }
    return gateway.call("get_fee_quote", args.toString());
  }

  public String getTicketStatus(TicketStatusQuery query) {
    String ticketId = query == null || query.ticketId() == null ? "" : query.ticketId();
    ObjectNode args = objectMapper.createObjectNode();
    args.put("ticketId", ticketId);
    return gateway.call("get_ticket_status", args.toString());
  }

  public String createTicket(CreateTicketQuery query) {
    CreateTicketQuery input = query == null ? new CreateTicketQuery("", "", null) : query;
    ObjectNode args = objectMapper.createObjectNode();
    args.put("category", input.category());
    args.put("summary", input.summary());
    if (input.priority() != null && !input.priority().isBlank()) {
      args.put("priority", input.priority());
    }
    String raw = gateway.call("create_ticket", args.toString());
    JsonNode parsed = read(raw);
    String key = parsed.path("idempotencyKey").asText();
    String body = parsed.path("body").asText();
    int status = parsed.path("status").asInt(500);
    ObjectNode audit = objectMapper.createObjectNode();
    if (!TurnContext.isEmpty()) {
      audit.put("customerId", TurnContext.customerId());
    }
    audit.put("category", input.category());
    audit.put("summary", input.summary());
    if (input.priority() != null && !input.priority().isBlank()) {
      audit.put("priority", input.priority());
    }
    audit.put("idempotencyKey", key);
    lastWriteArgs.set(CanonicalJson.json(audit));
    lastWriteError.set(status >= 400 || parsed.hasNonNull("error"));
    return body;
  }

  public String blockSim(BlockSimQuery query) {
    throw new IllegalStateException("A callback must not block a SIM.");
  }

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

  private JsonNode read(String raw) {
    try {
      return objectMapper.readTree(raw);
    } catch (Exception ex) {
      throw new IllegalStateException("The ticket result is invalid.", ex);
    }
  }
}
