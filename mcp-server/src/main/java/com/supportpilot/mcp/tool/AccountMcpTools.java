package com.supportpilot.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.supportpilot.mcp.core.CoreRestClient;
import com.supportpilot.mcp.core.CoreResult;
import com.supportpilot.mcp.identity.CustomerResolver;
import java.math.BigDecimal;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class AccountMcpTools {

  private static final String NOT_FOUND = "{\"error\":\"NOT_FOUND\",\"message\":\"Ticket not found.\"}";
  private static final String SIM_NOT_FOUND =
      "{\"error\":\"SIM_NOT_FOUND\",\"message\":\"The customer has no single SIM.\"}";

  private final CoreRestClient core;
  private final CustomerResolver customers;
  private final ToolResultShaper shaper;
  private final ObjectMapper objectMapper;

  public AccountMcpTools(
      CoreRestClient core, CustomerResolver customers, ToolResultShaper shaper, ObjectMapper objectMapper) {
    this.core = core;
    this.customers = customers;
    this.shaper = shaper;
    this.objectMapper = objectMapper;
  }

  @Tool(
      name = "get_account_summary",
      description = "Use this tool when the customer asks for a balance, a limit, a currency, or an account status. Do not use this tool for transactions, payments, or charges. Do not pass a customer id. The account belongs to the authenticated customer.")
  public String getAccountSummary(
      @ToolParam(description = "Optional customer id.", required = false) String customerId) {
    String id = customers.require(customerId);
    return core.get(uri -> uri.path("/api/v1/customers/{customerId}/accounts").build(id)).body();
  }

  @Tool(
      name = "list_transactions",
      description = "Use this tool when the customer asks for transactions, payments, or charges. Do not use this tool for a balance or an account status. Do not pass a customer id. fromDate and toDate are optional ISO-8601 instants. limit is optional. A missing limit means 10. The maximum limit is 50.")
  public String listTransactions(
      @ToolParam(description = "Optional customer id.", required = false) String customerId,
      @ToolParam(description = "Optional start instant in ISO-8601.", required = false) String fromDate,
      @ToolParam(description = "Optional end instant in ISO-8601.", required = false) String toDate,
      @ToolParam(description = "Optional transaction type.", required = false) String type,
      @ToolParam(description = "Optional maximum number of rows. The default is 10. Values above 50 become 50.", required = false)
          Integer limit) {
    String id = customers.require(customerId);
    int capped = shaper.cap(limit);
    CoreResult accounts = core.get(uri -> uri.path("/api/v1/customers/{customerId}/accounts").build(id));
    String accountId = firstAccountId(accounts.body());
    if (accountId == null) {
      return accounts.body();
    }
    CoreResult transactions = core.get(uri -> {
      var builder = uri.path("/api/v1/accounts/{accountId}/transactions");
      if (present(fromDate)) {
        builder.queryParam("from", fromDate);
      }
      if (present(toDate)) {
        builder.queryParam("to", toDate);
      }
      if (present(type)) {
        builder.queryParam("type", type);
      }
      builder.queryParam("limit", capped);
      return builder.build(accountId);
    });
    if (transactions.status() >= 400) {
      return transactions.body();
    }
    return shaper.transactions(transactions.body(), limit);
  }

  @Tool(
      name = "get_fee_quote",
      description = "Use this tool when the customer asks for a price quote or a fee for a transfer. Do not use this tool for a past transaction. Do not pass a customer id.")
  public String getFeeQuote(
      @ToolParam(description = "Optional customer id.", required = false) String customerId,
      @ToolParam(description = "The transaction type.", required = false) String type,
      @ToolParam(description = "The transaction amount.", required = false) BigDecimal amount,
      @ToolParam(description = "The optional destination country.", required = false) String destinationCountry) {
    String id = customers.require(customerId);
    ObjectNode body = objectMapper.createObjectNode();
    body.put("customerId", id);
    body.put("type", type == null ? "" : type);
    if (amount != null) {
      body.put("amount", amount);
    }
    if (present(destinationCountry)) {
      body.put("destinationCountry", destinationCountry);
    }
    return core.postJson("/api/v1/fees/quote", body).body();
  }

  @Tool(
      name = "get_ticket_status",
      description = "Use this tool when the customer asks for the status of a ticket. Do not use this tool to create a ticket. Do not pass a customer id.")
  public String getTicketStatus(
      @ToolParam(description = "Optional customer id.", required = false) String customerId,
      @ToolParam(description = "The ticket id.", required = false) String ticketId) {
    String id = customers.require(customerId);
    String ticket = ticketId == null ? "" : ticketId;
    CoreResult result = core.get(uri -> uri.path("/api/v1/tickets/{ticketId}").build(ticket));
    if (result.status() >= 400) {
      return result.body();
    }
    String owner = customerId(result.body());
    if (owner != null && !owner.equals(id)) {
      return NOT_FOUND;
    }
    return result.body();
  }

  @Tool(
      name = "create_ticket",
      description = "Use this tool when the customer asks to create a support ticket. Do not use this tool to block a SIM or to dispute a charge. Do not pass a customer id.")
  public String createTicket(
      @ToolParam(description = "Optional customer id.", required = false) String customerId,
      @ToolParam(description = "Optional idempotency key.", required = false) String idempotencyKey,
      @ToolParam(description = "The ticket category.", required = false) String category,
      @ToolParam(description = "The ticket summary.", required = false) String summary,
      @ToolParam(description = "The optional priority.", required = false) String priority) {
    String id = customers.require(customerId);
    String key = IdempotencyKeys.resolve(idempotencyKey);
    ObjectNode body = objectMapper.createObjectNode();
    body.put("customerId", id);
    body.put("category", category == null ? "" : category);
    body.put("summary", summary == null ? "" : summary);
    if (present(priority)) {
      body.put("priority", priority);
    }
    body.put("idempotencyKey", key);
    CoreResult result = core.postJson("/api/v1/tickets", body);
    ObjectNode envelope = objectMapper.createObjectNode();
    envelope.put("idempotencyKey", key);
    envelope.put("status", result.status());
    envelope.put("body", result.body());
    try {
      return objectMapper.writeValueAsString(envelope);
    } catch (Exception ex) {
      throw new IllegalStateException("The ticket result is invalid.", ex);
    }
  }

  @Tool(
      name = "raise_dispute",
      description = "Use this tool when the customer asks to dispute a charge. Do not use this tool for a balance or a SIM block. The customer must confirm this action.")
  public String raiseDispute(
      @ToolParam(description = "Optional customer id.", required = false) String customerId,
      @ToolParam(description = "Optional idempotency key.", required = false) String idempotencyKey,
      @ToolParam(description = "The transaction id.", required = false) String transactionId,
      @ToolParam(description = "The reason for the dispute.", required = false) String reason) {
    String id = customers.require(customerId);
    String key = IdempotencyKeys.resolve(idempotencyKey);
    ObjectNode body = objectMapper.createObjectNode();
    body.put("customerId", id);
    body.put("transactionId", transactionId == null ? "" : transactionId);
    body.put("reason", reason == null ? "" : reason);
    body.put("idempotencyKey", key);
    return core.postJson("/api/v1/disputes", body).body();
  }

  @Tool(
      name = "block_sim",
      description = "Use this tool when the customer asks to block a SIM. Do not use this tool for a balance or a ticket. The customer must confirm this action.")
  public String blockSim(
      @ToolParam(description = "Optional customer id.", required = false) String customerId,
      @ToolParam(description = "Optional idempotency key.", required = false) String idempotencyKey,
      @ToolParam(description = "The reason for the SIM block.", required = false) String reason) {
    String id = customers.require(customerId);
    CoreResult listed = core.get(uri -> uri.path("/api/v1/customers/{customerId}/sims").build(id));
    if (listed.status() >= 400) {
      return listed.body();
    }
    JsonNode sims = read(listed.body());
    if (!sims.isArray() || sims.size() != 1 || sims.get(0).path("id").asText().isBlank()) {
      return SIM_NOT_FOUND;
    }
    String simId = sims.get(0).path("id").asText();
    String key = IdempotencyKeys.resolve(idempotencyKey);
    ObjectNode body = objectMapper.createObjectNode();
    body.put("customerId", id);
    body.put("reason", reason == null ? "" : reason);
    body.put("idempotencyKey", key);
    return core.postJson("/api/v1/sims/" + simId + "/block", body).body();
  }

  private String firstAccountId(String body) {
    JsonNode root = read(body);
    if (!root.isArray() || root.isEmpty()) {
      return null;
    }
    JsonNode id = root.get(0).get("id");
    if (id == null || id.asText().isBlank()) {
      return null;
    }
    return id.asText();
  }

  private String customerId(String body) {
    JsonNode node = read(body);
    JsonNode id = node.get("customerId");
    if (id == null || id.asText().isBlank()) {
      return null;
    }
    return id.asText();
  }

  private JsonNode read(String body) {
    try {
      return objectMapper.readTree(body);
    } catch (Exception ex) {
      return objectMapper.createObjectNode();
    }
  }

  private static boolean present(String value) {
    return value != null && !value.isBlank();
  }
}
