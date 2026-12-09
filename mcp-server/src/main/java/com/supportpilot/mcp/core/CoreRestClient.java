package com.supportpilot.mcp.core;

import com.supportpilot.mcp.config.McpProperties;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.function.Function;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;

@Component
public class CoreRestClient {

  private final RestClient restClient;

  public CoreRestClient(McpProperties properties) {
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

  public CoreResult get(Function<UriBuilder, URI> uriFunction) {
    try {
      return read(uriFunction);
    } catch (ResourceAccessException ex) {
      return read(uriFunction);
    }
  }

  public CoreResult getPath(String path) {
    return get(uri -> uri.path(path).build());
  }

  public CoreResult postJson(String path, Object body) {
    try {
      return write(path, body);
    } catch (ResourceAccessException ex) {
      return write(path, body);
    }
  }

  private CoreResult read(Function<UriBuilder, URI> uriFunction) {
    try {
      ResponseEntity<String> entity = restClient.get().uri(uriFunction).retrieve().toEntity(String.class);
      String response = entity.getBody();
      return new CoreResult(entity.getStatusCode().value(), response == null ? "" : response);
    } catch (RestClientResponseException ex) {
      String response = ex.getResponseBodyAsString();
      return new CoreResult(ex.getStatusCode().value(), response == null ? "" : response);
    }
  }

  private CoreResult write(String path, Object body) {
    try {
      ResponseEntity<String> entity = restClient.post()
          .uri(path)
          .contentType(MediaType.APPLICATION_JSON)
          .body(body)
          .retrieve()
          .toEntity(String.class);
      String response = entity.getBody();
      return new CoreResult(entity.getStatusCode().value(), response == null ? "" : response);
    } catch (RestClientResponseException ex) {
      String response = ex.getResponseBodyAsString();
      return new CoreResult(ex.getStatusCode().value(), response == null ? "" : response);
    }
  }
}
