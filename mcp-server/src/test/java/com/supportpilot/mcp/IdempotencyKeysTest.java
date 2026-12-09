package com.supportpilot.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.mcp.config.McpProperties;
import com.supportpilot.mcp.core.CoreRestClient;
import com.supportpilot.mcp.identity.CustomerResolver;
import com.supportpilot.mcp.tool.AccountMcpTools;
import com.supportpilot.mcp.tool.ToolResultShaper;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class IdempotencyKeysTest {

  private static final String APPROVAL_ID = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb";
  private static final String SIM_ID = "22222222-2222-2222-2222-222222222002";

  private MockWebServer server;
  private AccountMcpTools tools;
  private final ObjectMapper objectMapper = new ObjectMapper();

  @BeforeEach
  void setUp() throws Exception {
    server = new MockWebServer();
    server.start();
    server.setDispatcher(new Dispatcher() {
      @Override
      public MockResponse dispatch(RecordedRequest request) {
        String path = request.getPath() == null ? "" : request.getPath();
        if (path.contains("/sims") && "GET".equals(request.getMethod())) {
          return json("[{\"id\":\"" + SIM_ID + "\"}]");
        }
        return json("{\"id\":\"T-1\",\"status\":\"OPEN\"}");
      }
    });
    MockEnvironment environment = new MockEnvironment();
    environment.setActiveProfiles("test");
    tools = new AccountMcpTools(
        new CoreRestClient(new McpProperties("mcp", baseUrl(), "test-core-key")),
        new CustomerResolver(environment),
        new ToolResultShaper(objectMapper),
        objectMapper);
  }

  @AfterEach
  void tearDown() throws Exception {
    server.shutdown();
  }

  @Test
  void missingKeyBecomesAUuidOnCreateTicket() throws Exception {
    tools.createTicket("C-1002", null, "GENERAL", "The card failed", "HIGH");
    RecordedRequest request = take();
    assertEquals("POST", request.getMethod());
    assertEquals("/api/v1/tickets", pathOnly(request));
    String key = objectMapper.readTree(request.getBody().readUtf8()).get("idempotencyKey").asText();
    assertNotEquals("", key);
    UUID.fromString(key);
  }

  @Test
  void suppliedUuidIsTheApprovalIdOnBlock() throws Exception {
    tools.blockSim("C-1002", APPROVAL_ID, "the phone was lost");
    RecordedRequest sims = take();
    assertEquals("GET", sims.getMethod());
    RecordedRequest block = take();
    assertEquals("POST", block.getMethod());
    assertEquals("/api/v1/sims/" + SIM_ID + "/block", pathOnly(block));
    assertEquals(APPROVAL_ID, objectMapper.readTree(block.getBody().readUtf8()).get("idempotencyKey").asText());
  }

  private RecordedRequest take() throws Exception {
    RecordedRequest request = server.takeRequest(5, TimeUnit.SECONDS);
    if (request == null) {
      throw new AssertionError("Core did not receive a request.");
    }
    return request;
  }

  private static String pathOnly(RecordedRequest request) {
    String path = request.getPath();
    int query = path.indexOf('?');
    return query < 0 ? path : path.substring(0, query);
  }

  private String baseUrl() {
    String url = server.url("/").toString();
    return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
  }

  private static MockResponse json(String body) {
    return new MockResponse().setResponseCode(200).addHeader("Content-Type", "application/json").setBody(body);
  }
}
