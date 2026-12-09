package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractAgentPostgresTest {

  protected static final String ACCOUNTS_BODY =
      "[{\"id\":\"11111111-1111-1111-1111-111111111002\"}]";

  protected static final String TRANSACTIONS_BODY =
      "[{\"type\":\"BILL_PAY\",\"amount\":2500.00,\"reference\":\"BILL-C1002-DUP\"},{\"type\":\"BILL_PAY\",\"amount\":2500.00,\"reference\":\"BILL-C1002-DUP\"}]";

  protected static final PostgreSQLContainer<?> POSTGRES;
  protected static final MockWebServer CORE = new MockWebServer();

  static {
    POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"))
        .withDatabaseName("supportpilot")
        .withUsername("supportpilot")
        .withPassword("supportpilot");
    POSTGRES.start();
    try {
      CORE.start();
    } catch (Exception ex) {
      throw new IllegalStateException("MockWebServer did not start.", ex);
    }
  }

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("core.base-url", AbstractAgentPostgresTest::coreBaseUrl);
  }

  @Autowired
  protected MockMvc mockMvc;

  @Autowired
  protected ObjectMapper objectMapper;

  @BeforeEach
  void resetCore() throws InterruptedException {
    while (CORE.takeRequest(10, TimeUnit.MILLISECONDS) != null) {
      // Drop a request left by an earlier test.
    }
    CORE.setDispatcher(new Dispatcher() {
      @Override
      public MockResponse dispatch(RecordedRequest request) {
        String path = request.getPath() == null ? "" : request.getPath();
        if (path.contains("/transactions")) {
          return json(TRANSACTIONS_BODY);
        }
        if (path.contains("/accounts")) {
          return json(ACCOUNTS_BODY);
        }
        return new MockResponse().setResponseCode(404);
      }
    });
  }

  protected String login(String customerId) throws Exception {
    String body = mockMvc.perform(post("/api/auth/demo-login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"customerId\":\"" + customerId + "\"}"))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
    return objectMapper.readTree(body).get("token").asText();
  }

  protected RecordedRequest takeCoreRequest() throws InterruptedException {
    RecordedRequest request = CORE.takeRequest(5, TimeUnit.SECONDS);
    assertNotNull(request);
    return request;
  }

  protected static String pathOnly(RecordedRequest request) {
    String path = request.getPath();
    int query = path.indexOf('?');
    return query < 0 ? path : path.substring(0, query);
  }

  protected static String queryParam(RecordedRequest request, String name) {
    String path = request.getPath();
    int query = path.indexOf('?');
    if (query < 0) {
      return null;
    }
    for (String part : path.substring(query + 1).split("&")) {
      String[] pair = part.split("=", 2);
      if (pair[0].equals(name)) {
        return pair.length == 2 ? pair[1] : "";
      }
    }
    return null;
  }

  private static MockResponse json(String body) {
    return new MockResponse().setResponseCode(200).addHeader("Content-Type", "application/json").setBody(body);
  }

  private static String coreBaseUrl() {
    String url = CORE.url("/").toString();
    if (url.endsWith("/")) {
      return url.substring(0, url.length() - 1);
    }
    return url;
  }
}
