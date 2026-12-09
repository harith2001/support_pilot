package com.supportpilot.agent.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Component;

@Component
public class AccountTools {

  private static final String LIMIT_ERROR = "{\"error\":\"TOOL_ERROR\",\"message\":\"The limit is invalid.\"}";
  private static final String INSTANT_ERROR = "{\"error\":\"TOOL_ERROR\",\"message\":\"The instant is invalid.\"}";

  private final McpToolGateway gateway;
  private final ObjectMapper objectMapper;

  public AccountTools(McpToolGateway gateway, ObjectMapper objectMapper) {
    this.gateway = gateway;
    this.objectMapper = objectMapper;
  }

  public String getAccountSummary() {
    return gateway.call("get_account_summary", "{}");
  }

  public String listTransactions(ListTransactionsQuery query) {
    ListTransactionsQuery input = query == null ? new ListTransactionsQuery(null, null, null, null) : query;
    if (input.limit() != null && input.limit() < 1) {
      return LIMIT_ERROR;
    }
    if (invalidInstant(input.fromDate()) || invalidInstant(input.toDate())) {
      return INSTANT_ERROR;
    }
    int limit = input.limit() == null ? 10 : Math.min(input.limit(), 50);
    ObjectNode args = objectMapper.createObjectNode();
    String fromDate = blankToNull(input.fromDate());
    String toDate = blankToNull(input.toDate());
    String type = blankToNull(input.type());
    if (fromDate != null) {
      args.put("fromDate", fromDate);
    }
    if (toDate != null) {
      args.put("toDate", toDate);
    }
    if (type != null) {
      args.put("type", type);
    }
    args.put("limit", limit);
    return gateway.call("list_transactions", args.toString());
  }

  private static boolean invalidInstant(String value) {
    if (value == null || value.isBlank()) {
      return false;
    }
    try {
      Instant.parse(value);
      return false;
    } catch (DateTimeParseException ex) {
      return true;
    }
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }
}
