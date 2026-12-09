package com.supportpilot.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ClosedInspectorIdentityTest {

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
    registry.add("core.base-url", ClosedInspectorIdentityTest::coreBaseUrl);
    registry.add("mcp.token", () -> "test-mcp-token");
    registry.add("core.api-key", () -> "test-core-key");
  }

  @Test
  void inspectorAndCustomerHeaderAreNotFound() throws Exception {
    HttpClient http = HttpClient.newHttpClient();
    HttpResponse<String> inspector = http.send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/dev/inspector"))
            .header("Authorization", "Bearer test-mcp-token")
            .GET()
            .build(),
        HttpResponse.BodyHandlers.ofString());
    assertEquals(404, inspector.statusCode());

    int before = CORE.getRequestCount();
    HttpResponse<String> rejected = http.send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/sse"))
            .header("Authorization", "Bearer test-mcp-token")
            .header("X-Customer-Id", "C-1002")
            .header("Accept", "text/event-stream")
            .GET()
            .build(),
        HttpResponse.BodyHandlers.ofString());
    assertEquals(404, rejected.statusCode());
    assertEquals(before, CORE.getRequestCount());
  }

  private static String coreBaseUrl() {
    String url = CORE.url("/").toString();
    return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
  }
}
