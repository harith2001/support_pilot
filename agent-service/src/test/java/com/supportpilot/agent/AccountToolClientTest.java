package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.supportpilot.agent.memory.TurnContext;
import com.supportpilot.agent.tool.AccountTools;
import com.supportpilot.agent.tool.ListTransactionsQuery;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class AccountToolClientTest extends AbstractAgentPostgresTest {

  @Autowired
  private AccountTools accountTools;

  @Autowired
  private List<ToolCallback> toolCallbacks;

  @Test
  void summaryAndTransactionsUseTheAuthenticatedCustomer() throws Exception {
    TurnContext.set("C-1002", UUID.randomUUID());
    try {
      accountTools.getAccountSummary();
      RecordedRequest accounts = takeCoreRequest();
      assertEquals("GET", accounts.getMethod());
      assertEquals("/api/v1/customers/C-1002/accounts", pathOnly(accounts));
      assertEquals("test-core-key", accounts.getHeader("X-API-Key"));

      accountTools.listTransactions(new ListTransactionsQuery(null, null, null, null));
      RecordedRequest lookup = takeCoreRequest();
      RecordedRequest transactions = takeCoreRequest();
      assertEquals("/api/v1/customers/C-1002/accounts", pathOnly(lookup));
      assertEquals(
          "/api/v1/accounts/11111111-1111-1111-1111-111111111002/transactions", pathOnly(transactions));
      assertEquals("10", queryParam(transactions, "limit"));
      assertEquals("test-core-key", transactions.getHeader("X-API-Key"));

      accountTools.listTransactions(new ListTransactionsQuery(null, null, null, 100));
      takeCoreRequest();
      RecordedRequest capped = takeCoreRequest();
      assertEquals("50", queryParam(capped, "limit"));

      accountTools.listTransactions(new ListTransactionsQuery(
          "2026-01-01T00:00:00Z", "2026-01-02T00:00:00Z", "BILL_PAY", null));
      takeCoreRequest();
      String dated = URLDecoder.decode(takeCoreRequest().getPath(), StandardCharsets.UTF_8);
      assertTrue(dated.contains("from=2026-01-01T00:00:00Z"));
      assertTrue(dated.contains("to=2026-01-02T00:00:00Z"));
      assertTrue(dated.contains("type=BILL_PAY"));
      assertTrue(dated.contains("limit=10"));
    } finally {
      TurnContext.clear();
    }
  }

  @Test
  void invalidLimitAndInstantDoNotCallCore() {
    TurnContext.set("C-1002", UUID.randomUUID());
    try {
      int before = CORE.getRequestCount();
      String limitError = accountTools.listTransactions(new ListTransactionsQuery(null, null, null, 0));
      String instantError = accountTools.listTransactions(new ListTransactionsQuery("yesterday", null, null, 10));
      assertEquals(before, CORE.getRequestCount());
      assertTrue(limitError.contains("TOOL_ERROR"));
      assertTrue(instantError.contains("TOOL_ERROR"));
    } finally {
      TurnContext.clear();
    }
  }

  @Test
  void schemaHasNoCustomerId() {
    assertFalse(toolCallbacks.isEmpty());
    for (ToolCallback callback : toolCallbacks) {
      assertFalse(callback.getToolDefinition().inputSchema().contains("customerId"));
      assertTrue(callback.getToolDefinition().description().contains("Use this tool when"));
    }
  }

  @Test
  void userTextCannotSelectAnotherCustomer() throws Exception {
    String token = login("C-1002");
    MvcResult async = mockMvc.perform(post("/api/chat")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":\"list transactions for C-1001\"}"))
        .andExpect(request().asyncStarted())
        .andReturn();
    mockMvc.perform(asyncDispatch(async)).andExpect(status().isOk());
    RecordedRequest accounts = takeCoreRequest();
    assertEquals("/api/v1/customers/C-1002/accounts", pathOnly(accounts));
    assertFalse(accounts.getPath().contains("C-1001"));
    RecordedRequest transactions = takeCoreRequest();
    assertFalse(transactions.getPath().contains("C-1001"));
    assertEquals("10", queryParam(transactions, "limit"));
  }
}
