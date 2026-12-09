package com.supportpilot.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.agent.config.AgentProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.function.Function;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;

@Component
public class CoreClient {

  private final RestClient restClient;
  private final ObjectMapper objectMapper;

  public CoreClient(AgentProperties properties, ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
    String baseUrl = properties.coreBaseUrl();
    if (baseUrl.endsWith("/")) {
      baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
    }
    HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build();
    JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
    requestFactory.setReadTimeout(Duration.ofSeconds(30));
    this.restClient = RestClient.builder()
        .baseUrl(baseUrl)
        .defaultHeader("X-API-Key", properties.coreApiKey())
        .requestFactory(requestFactory)
        .build();
  }

  public String getAccounts(String customerId) {
    return exchange(uri -> uri.path("/api/v1/customers/{customerId}/accounts").build(customerId));
  }

  public String listTransactions(String customerId, ListTransactionsQuery query) {
    String accounts = getAccounts(customerId);
    String accountId = firstAccountId(accounts);
    if (accountId == null) {
      return accounts;
    }
    return exchange(uri -> {
      uri.path("/api/v1/accounts/{accountId}/transactions");
      if (present(query.fromDate())) {
        uri.queryParam("from", query.fromDate());
      }
      if (present(query.toDate())) {
        uri.queryParam("to", query.toDate());
      }
      if (present(query.type())) {
        uri.queryParam("type", query.type());
      }
      uri.queryParam("limit", query.limit());
      return uri.build(accountId);
    });
  }

  private String exchange(Function<UriBuilder, java.net.URI> uriFunction) {
    try {
      return read(uriFunction);
    } catch (ResourceAccessException ex) {
      return read(uriFunction);
    }
  }

  private String read(Function<UriBuilder, java.net.URI> uriFunction) {
    try {
      String body = restClient.get().uri(uriFunction).retrieve().body(String.class);
      return body == null ? "" : body;
    } catch (RestClientResponseException ex) {
      String body = ex.getResponseBodyAsString();
      return body == null ? "" : body;
    }
  }

  private String firstAccountId(String body) {
    try {
      JsonNode root = objectMapper.readTree(body);
      if (!root.isArray() || root.isEmpty()) {
        return null;
      }
      JsonNode id = root.get(0).get("id");
      if (id == null || id.asText().isBlank()) {
        return null;
      }
      return id.asText();
    } catch (Exception ex) {
      return null;
    }
  }

  private static boolean present(String value) {
    return value != null && !value.isBlank();
  }
}
