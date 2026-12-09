package com.supportpilot.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.mcp.config.McpProperties;
import com.supportpilot.mcp.core.CoreRestClient;
import com.supportpilot.mcp.identity.CustomerResolver;
import com.supportpilot.mcp.tool.AccountMcpTools;
import com.supportpilot.mcp.tool.ToolResultShaper;
import java.math.BigDecimal;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class CoreRestClientTest {

  private static final String KEY = "test-core-key";

  private MockWebServer server;
  private AccountMcpTools tools;

  @BeforeEach
  void setUp() throws Exception {
    server = new MockWebServer();
    server.start();
    server.setDispatcher(new Dispatcher() {
      @Override
      public MockResponse dispatch(RecordedRequest request) {
        String path = request.getPath() == null ? "" : request.getPath();
        if (path.contains("/sims") && "GET".equals(request.getMethod())) {
          return json("[{\"id\":\"22222222-2222-2222-2222-222222222002\"}]");
        }
        if (path.contains("/accounts") && !path.contains("/transactions")) {
          return json("[{\"id\":\"11111111-1111-1111-1111-111111111002\"}]");
        }
        if (path.contains("/transactions")) {
          return json("[]");
        }
        if (path.contains("/tickets/") && "GET".equals(request.getMethod())) {
          return json("{\"id\":\"T-1\",\"customerId\":\"C-1002\",\"status\":\"OPEN\"}");
        }
        return json("{\"ok\":true}");
      }
    });
    MockEnvironment environment = new MockEnvironment();
    environment.setActiveProfiles("test");
    ObjectMapper mapper = new ObjectMapper();
    tools = new AccountMcpTools(
        new CoreRestClient(new McpProperties("mcp", baseUrl(), KEY)),
        new CustomerResolver(environment),
        new ToolResultShaper(mapper),
        mapper);
  }

  @AfterEach
  void tearDown() throws Exception {
    server.shutdown();
  }

  @Test
  void eachToolPathSendsTheCoreApiKey() throws Exception {
    tools.getAccountSummary("C-1002");
    assertKey(take());
    tools.listTransactions("C-1002", null, null, null, 10);
    assertKey(take());
    assertKey(take());
    tools.getFeeQuote("C-1002", "P2P", new BigDecimal("25.5"), "IN");
    assertKey(take());
    tools.getTicketStatus("C-1002", "T-1");
    assertKey(take());
    tools.createTicket("C-1002", null, "GENERAL", "summary", "HIGH");
    assertKey(take());
    tools.raiseDispute("C-1002", "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "duplicate");
    assertKey(take());
    tools.blockSim("C-1002", "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "lost");
    assertKey(take());
    assertKey(take());
  }

  private void assertKey(RecordedRequest request) {
    assertEquals(KEY, request.getHeader("X-API-Key"));
  }

  private RecordedRequest take() throws Exception {
    RecordedRequest request = server.takeRequest(5, TimeUnit.SECONDS);
    if (request == null) {
      throw new AssertionError("Core did not receive a request.");
    }
    return request;
  }

  private String baseUrl() {
    String url = server.url("/").toString();
    return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
  }

  private static MockResponse json(String body) {
    return new MockResponse().setResponseCode(200).addHeader("Content-Type", "application/json").setBody(body);
  }
}
