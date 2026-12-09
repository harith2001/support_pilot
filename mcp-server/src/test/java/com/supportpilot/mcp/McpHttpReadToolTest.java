package com.supportpilot.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("dev")
class McpHttpReadToolTest {

  private static final MockWebServer CORE = new MockWebServer();

  @LocalServerPort
  private int port;

  @BeforeAll
  static void startCore() throws Exception {
    CORE.start();
  }

  @AfterAll
  static void stopCore() throws Exception {
    CORE.shutdown();
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("core.base-url", McpHttpReadToolTest::coreBaseUrl);
    registry.add("mcp.token", () -> "dev-mcp-token");
    registry.add("core.api-key", () -> "dev-core-key");
  }

  @Test
  void httpListAndAccountSummaryUseTheDevToken() throws Exception {
    CORE.enqueue(new MockResponse()
        .setResponseCode(200)
        .addHeader("Content-Type", "application/json")
        .setBody("[{\"id\":\"11111111-1111-1111-1111-111111111002\"}]"));
    try (McpSyncClient client = McpClients.open(port, "dev-mcp-token", null)) {
      Set<String> names = client.listTools().tools().stream().map(McpSchema.Tool::name).collect(Collectors.toSet());
      assertEquals(
          Set.of(
              "get_account_summary",
              "list_transactions",
              "get_fee_quote",
              "get_ticket_status",
              "create_ticket",
              "raise_dispute",
              "block_sim"),
          names);
      assertFalse(names.contains("search_knowledge_base"));
      client.callTool(new McpSchema.CallToolRequest("get_account_summary", java.util.Map.of("customerId", "C-1002")));
    }
    RecordedRequest request = CORE.takeRequest(5, TimeUnit.SECONDS);
    assertEquals("GET", request.getMethod());
    assertEquals("/api/v1/customers/C-1002/accounts", pathOnly(request));
    assertEquals("dev-core-key", request.getHeader("X-API-Key"));
  }

  private static String pathOnly(RecordedRequest request) {
    String path = request.getPath();
    int query = path.indexOf('?');
    return query < 0 ? path : path.substring(0, query);
  }

  private static String coreBaseUrl() {
    String url = CORE.url("/").toString();
    return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
  }
}
