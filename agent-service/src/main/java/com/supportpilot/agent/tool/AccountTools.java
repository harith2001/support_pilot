package com.supportpilot.agent.tool;

import com.supportpilot.agent.memory.TurnContext;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

@Component
public class AccountTools {

  private static final String LIMIT_ERROR = "{\"error\":\"TOOL_ERROR\",\"message\":\"The limit is invalid.\"}";
  private static final String INSTANT_ERROR = "{\"error\":\"TOOL_ERROR\",\"message\":\"The instant is invalid.\"}";

  private final CoreClient coreClient;

  public AccountTools(CoreClient coreClient) {
    this.coreClient = coreClient;
  }

  @Tool(
      name = "get_account_summary",
      description = "Use this tool when the customer asks for a balance, a limit, a currency, or an account status. Do not use this tool for transactions, payments, or charges. Do not pass a customer id. The account belongs to the authenticated customer.")
  public String getAccountSummary() {
    return coreClient.getAccounts(TurnContext.customerId());
  }

  @Tool(
      name = "list_transactions",
      description = "Use this tool when the customer asks for transactions, payments, or charges. Do not use this tool for a balance or an account status. Do not pass a customer id. fromDate and toDate are optional ISO-8601 instants. limit is optional. A missing limit means 10. The maximum limit is 50.")
  public String listTransactions(ListTransactionsQuery query) {
    ListTransactionsQuery input = query == null ? new ListTransactionsQuery(null, null, null, null) : query;
    if (input.limit() != null && input.limit() < 1) {
      return LIMIT_ERROR;
    }
    if (invalidInstant(input.fromDate()) || invalidInstant(input.toDate())) {
      return INSTANT_ERROR;
    }
    int limit = input.limit() == null ? 10 : Math.min(input.limit(), 50);
    ListTransactionsQuery normalized = new ListTransactionsQuery(
        blankToNull(input.fromDate()), blankToNull(input.toDate()), blankToNull(input.type()), limit);
    return coreClient.listTransactions(TurnContext.customerId(), normalized);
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
