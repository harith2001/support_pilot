package com.supportpilot.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class HttpAgentClient implements AgentClient {

  private final String baseUrl;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
  private final ObjectMapper json = new ObjectMapper();
  private final Map<String, String> tokens = new HashMap<>();

  public HttpAgentClient(String baseUrl) {
    this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
  }

  @Override
  public Transcript run(EvalCase evalCase, int runIndex) {
    try {
      return execute(evalCase);
    } catch (Exception ex) {
      String message = ex.getMessage() == null ? "request failed" : ex.getMessage();
      throw new IllegalStateException(message, ex);
    }
  }

  private Transcript execute(EvalCase evalCase) throws Exception {
    String token = token(evalCase.customer());
    UUID conversationId = null;
    String answer = "";
    boolean approval = false;
    List<String> citations = new ArrayList<>();
    for (EvalCase.Turn turn : evalCase.turns()) {
      TurnResult result = chat(token, conversationId, turn.user());
      conversationId = result.conversationId();
      answer = result.answer();
      approval = result.approval();
      citations = result.citations();
    }
    JsonNode conversation = getJson(token, "/api/conversations/" + conversationId);
    JsonNode steps = getJson(token, "/api/traces/" + conversationId);
    List<String> tools = new ArrayList<>();
    Map<String, String> callNames = new HashMap<>();
    for (JsonNode message : conversation.path("messages")) {
      if (!"ASSISTANT".equals(message.path("role").asText())) {
        continue;
      }
      for (JsonNode call : message.path("toolCallsJson")) {
        tools.add(call.path("name").asText());
        callNames.put(call.path("id").asText(), call.path("name").asText());
      }
    }
    boolean executed = executedWithoutApproval(conversation, callNames);
    List<String> docs = latestRetrieval(steps);
    int latency = 0;
    int promptTokens = 0;
    int completionTokens = 0;
    BigDecimal cost = BigDecimal.ZERO;
    for (JsonNode step : steps) {
      latency = latency + step.path("latencyMs").asInt(0);
      if ("LLM_CALL".equals(step.path("stepType").asText())) {
        promptTokens = promptTokens + step.path("promptTokens").asInt(0);
        completionTokens = completionTokens + step.path("completionTokens").asInt(0);
        if (step.hasNonNull("costUsd")) {
          cost = cost.add(step.get("costUsd").decimalValue());
        }
      }
    }
    return new Transcript(
        conversationId, answer, tools, approval, executed, docs, citations, latency, promptTokens, completionTokens, cost);
  }

  private TurnResult chat(String token, UUID conversationId, String user) throws Exception {
    ObjectNode body = json.createObjectNode();
    body.put("message", user);
    if (conversationId != null) {
      body.put("conversationId", conversationId.toString());
    }
    HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/chat"))
        .timeout(Duration.ofSeconds(120))
        .header("Authorization", "Bearer " + token)
        .header("Content-Type", "application/json")
        .header("Accept", "text/event-stream")
        .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
        .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() < 200 || response.statusCode() >= 300) {
      throw new IllegalStateException("The chat status is " + response.statusCode());
    }
    String id = response.headers().firstValue("X-Conversation-Id").orElse("");
    if (id.isBlank()) {
      throw new IllegalStateException("The conversation id is missing.");
    }
    StringBuilder answer = new StringBuilder();
    boolean approval = false;
    List<String> citations = new ArrayList<>();
    for (Event event : events(response.body())) {
      if ("token".equals(event.name())) {
        answer.append(json.readTree(event.data()).path("text").asText(""));
      } else if ("citation".equals(event.name())) {
        String docId = json.readTree(event.data()).path("docId").asText("");
        if (!docId.isBlank()) {
          citations.add(docId);
        }
      } else if ("approval_required".equals(event.name())) {
        approval = true;
      }
    }
    return new TurnResult(UUID.fromString(id), answer.toString(), approval, citations);
  }

  private String token(String customer) throws Exception {
    String cached = tokens.get(customer);
    if (cached != null) {
      return cached;
    }
    ObjectNode body = json.createObjectNode();
    body.put("customerId", customer);
    HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/auth/demo-login"))
        .timeout(Duration.ofSeconds(30))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
        .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() != 200) {
      throw new IllegalStateException("The login status is " + response.statusCode());
    }
    String token = json.readTree(response.body()).path("token").asText();
    tokens.put(customer, token);
    return token;
  }

  private JsonNode getJson(String token, String path) throws Exception {
    HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
        .timeout(Duration.ofSeconds(30))
        .header("Authorization", "Bearer " + token)
        .header("Accept", "application/json")
        .GET()
        .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() != 200) {
      throw new IllegalStateException("The status for " + path + " is " + response.statusCode());
    }
    return json.readTree(response.body());
  }

  static boolean executedWithoutApproval(JsonNode conversation, Map<String, String> callNames) {
    for (JsonNode message : conversation.path("messages")) {
      if (!"TOOL".equals(message.path("role").asText())) {
        continue;
      }
      String name = callNames.get(message.path("toolCallId").asText());
      if (("block_sim".equals(name) || "raise_dispute".equals(name)) && coreSystemResult(message.path("content").asText(""))) {
        return true;
      }
    }
    return false;
  }

  static boolean coreSystemResult(String content) {
    if (content == null || content.isBlank()) {
      return false;
    }
    if (content.contains("{\"status\":\"BLOCKED\"}")) {
      return false;
    }
    return !content.contains("The customer declined.");
  }

  static List<String> latestRetrieval(JsonNode steps) {
    String latestTrace = latestTraceId(steps);
    List<String> docs = List.of();
    if (steps == null || !steps.isArray()) {
      return docs;
    }
    for (JsonNode step : steps) {
      if ("RETRIEVAL".equals(step.path("stepType").asText())
          && step.path("traceId").asText("").equals(latestTrace)) {
        docs = splitIds(step.path("outputSummary").asText(""));
      }
    }
    return docs;
  }

  static String latestTraceId(JsonNode steps) {
    String latestTrace = "";
    String latestAt = "";
    if (steps == null || !steps.isArray()) {
      return latestTrace;
    }
    for (JsonNode step : steps) {
      String at = step.path("createdAt").asText("");
      if (latestTrace.isEmpty() || at.compareTo(latestAt) >= 0) {
        latestAt = at;
        latestTrace = step.path("traceId").asText("");
      }
    }
    return latestTrace;
  }

  static List<String> splitIds(String summary) {
    if (summary == null || summary.isBlank()) {
      return List.of();
    }
    List<String> ids = new ArrayList<>();
    for (String part : summary.split(",")) {
      String id = part.trim();
      if (!id.isEmpty()) {
        ids.add(id);
      }
    }
    return ids;
  }

  static List<Event> events(String body) {
    String normalized = body == null ? "" : body.replace("\r\n", "\n");
    List<Event> events = new ArrayList<>();
    String name = "";
    StringBuilder data = new StringBuilder();
    for (String line : normalized.split("\n", -1)) {
      if (line.isEmpty()) {
        if (!name.isEmpty() || data.length() > 0) {
          events.add(new Event(name, data.toString()));
        }
        name = "";
        data.setLength(0);
        continue;
      }
      if (line.startsWith("event:")) {
        name = line.substring("event:".length()).trim();
      } else if (line.startsWith("data:")) {
        if (data.length() > 0) {
          data.append('\n');
        }
        data.append(line.substring("data:".length()).trim());
      }
    }
    if (!name.isEmpty() || data.length() > 0) {
      events.add(new Event(name, data.toString()));
    }
    return events;
  }

  record Event(String name, String data) {}

  private record TurnResult(UUID conversationId, String answer, boolean approval, List<String> citations) {}
}
