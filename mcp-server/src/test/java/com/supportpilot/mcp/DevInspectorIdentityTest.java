package com.supportpilot.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.TimeUnit;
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
class DevInspectorIdentityTest {

  private static final MockWebServer CORE = new MockWebServer();
  private final ObjectMapper objectMapper = new ObjectMapper();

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
    registry.add("core.base-url", DevInspectorIdentityTest::coreBaseUrl);
    registry.add("mcp.token", () -> "dev-mcp-token");
    registry.add("core.api-key", () -> "dev-core-key");
  }

  @Test
  void inspectorAndToolCallUseTheHeaderCustomer() throws Exception {
    HttpResponse<String> probe = HttpClient.newHttpClient().send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/dev/inspector"))
            .header("Authorization", "Bearer dev-mcp-token")
            .header("X-Customer-Id", "C-1002")
            .GET()
            .build(),
        HttpResponse.BodyHandlers.ofString());
    assertEquals(200, probe.statusCode());
    assertEquals("C-1002", objectMapper.readTree(probe.body()).get("customerId").asText());

    CORE.enqueue(new MockResponse()
        .setResponseCode(200)
        .addHeader("Content-Type", "application/json")
        .setBody("[{\"id\":\"11111111-1111-1111-1111-111111111002\"}]"));
    try (McpSyncClient client = McpClients.open(port, "dev-mcp-token", "C-1002")) {
      client.callTool(new McpSchema.CallToolRequest("get_account_summary", Map.of()));
    }
    RecordedRequest request = CORE.takeRequest(5, TimeUnit.SECONDS);
    assertEquals("/api/v1/customers/C-1002/accounts", pathOnly(request));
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
