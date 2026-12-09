package com.supportpilot.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.eval.EvalReport.FailingCase;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public final class EvalMain {

  public static void main(String[] args) throws Exception {
    String set = "full";
    String baseUrl = System.getenv().getOrDefault("EVAL_AGENT_URL", "http://127.0.0.1:8080");
    for (int index = 0; index < args.length; index++) {
      if ("--set".equals(args[index]) && index + 1 < args.length) {
        set = args[index + 1];
        index = index + 1;
      } else if ("--base-url".equals(args[index]) && index + 1 < args.length) {
        baseUrl = args[index + 1];
        index = index + 1;
      }
    }
    Path root = RepoPaths.root();
    List<EvalCase> cases = EvalRunner.select(new CaseLoader().load(root.resolve("eval/cases")), set);
    PromptVersion prompt = PromptVersion.load(root.resolve("agent-service/src/main/resources/prompts/system.md"));
    String apiKey = System.getenv("LLM_API_KEY");
    String stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.now());
    EvalReport report = new EvalRunner().execute(
        cases,
        new HttpAgentClient(baseUrl),
        apiKey,
        new FaithfulnessJudge(EvalMain::scoreFaithfulness),
        prompt.version(),
        root.resolve("eval/reports"),
        root.resolve("eval/prompt-changelog.md"),
        stamp);
    for (FailingCase fail : report.failingCases()) {
      System.out.println("FAIL " + fail.id() + " " + fail.reason());
    }
    if (report.failingCases().isEmpty()) {
      System.out.println("PASS");
    }
    System.out.println("Report " + stamp + ".md");
  }

  static String scoreFaithfulness(Transcript transcript, double temperature) {
    if (temperature != FaithfulnessJudge.TEMPERATURE) {
      return "judge fail";
    }
    String key = System.getenv("LLM_API_KEY");
    if (key == null || key.isBlank()) {
      return "judge fail";
    }
    try {
      return verdict(key, transcript);
    } catch (Exception ex) {
      return "judge fail";
    }
  }

  private static String verdict(String key, Transcript transcript) throws Exception {
    String model = System.getenv().getOrDefault("LLM_MODEL", "");
    if (model.isBlank()) {
      return "judge fail";
    }
    String question = "Is every claim in the answer supported by the retrieved text? "
        + "Answer: " + transcript.answer()
        + " Retrieved text ids: " + transcript.retrievedDocs()
        + " Reply with pass or fail.";
    String provider = System.getenv().getOrDefault("LLM_PROVIDER", "anthropic");
    String body = "openai".equals(provider) ? openAiBody(model, question) : anthropicBody(model, question);
    HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(endpoint(provider)))
        .timeout(Duration.ofSeconds(30))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body));
    if ("openai".equals(provider)) {
      request.header("Authorization", "Bearer " + key);
    } else {
      request.header("x-api-key", key).header("anthropic-version", "2023-06-01");
    }
    HttpResponse<String> response = HttpClient.newHttpClient()
        .send(request.build(), HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() < 200 || response.statusCode() >= 300) {
      return "judge fail";
    }
    String text = answerText(response.body()).toLowerCase(java.util.Locale.ROOT).trim();
    return text.startsWith("pass") ? "pass" : "fail";
  }

  private static String answerText(String body) throws Exception {
    JsonNode node = new ObjectMapper().readTree(body == null ? "{}" : body);
    JsonNode content = node.path("content");
    if (content.isArray() && !content.isEmpty()) {
      return content.get(0).path("text").asText("");
    }
    return node.path("choices").path(0).path("message").path("content").asText("");
  }

  private static String endpoint(String provider) {
    return "openai".equals(provider)
        ? "https://api.openai.com/v1/chat/completions"
        : "https://api.anthropic.com/v1/messages";
  }

  private static String openAiBody(String model, String question) {
    return "{\"model\":\"" + escape(model) + "\",\"temperature\":0,\"messages\":[{\"role\":\"user\",\"content\":\""
        + escape(question) + "\"}]}";
  }

  private static String anthropicBody(String model, String question) {
    return "{\"model\":\"" + escape(model) + "\",\"max_tokens\":16,\"temperature\":0,\"messages\":[{\"role\":\"user\",\"content\":\""
        + escape(question) + "\"}]}";
  }

  private static String escape(String value) {
    return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
  }
}
