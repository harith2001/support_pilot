package com.supportpilot.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.supportpilot.eval.EvalReport.FailingCase;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ReportWriter {

  private final ObjectMapper json = new ObjectMapper()
      .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
      .enable(SerializationFeature.INDENT_OUTPUT);

  public Map<String, Object> diff(Path directory, List<FailingCase> failing) throws IOException {
    if (directory == null || !Files.isDirectory(directory)) {
      return Map.of();
    }
    List<Path> previous = new ArrayList<>();
    try (var files = Files.list(directory)) {
      previous.addAll(files.filter(path -> path.getFileName().toString().endsWith(".json")).sorted().toList());
    }
    if (previous.isEmpty()) {
      return Map.of();
    }
    Path last = previous.get(previous.size() - 1);
    Set<String> before = new LinkedHashSet<>();
    JsonNode node = json.readTree(last.toFile());
    for (JsonNode item : node.path("failing_cases")) {
      before.add(item.path("id").asText());
    }
    List<String> regressions = new ArrayList<>();
    for (FailingCase fail : failing) {
      if (!before.contains(fail.id())) {
        regressions.add(fail.id());
      }
    }
    Map<String, Object> diff = new LinkedHashMap<>();
    diff.put("previous", last.getFileName().toString());
    diff.put("regressions", regressions);
    return diff;
  }

  public void write(Path directory, String stamp, EvalReport report) throws IOException {
    if (stamp.indexOf(':') >= 0) {
      throw new IllegalArgumentException("The report name is invalid.");
    }
    Files.createDirectories(directory);
    Path markdown = directory.resolve(stamp + ".md");
    Path data = directory.resolve(stamp + ".json");
    json.writeValue(data.toFile(), report);
    Files.writeString(markdown, markdown(report));
  }

  public void appendChangelog(Path file, String reportFile, String version) throws IOException {
    if (!Files.exists(file)) {
      Files.createDirectories(file.getParent());
      Files.writeString(file, """
          # Prompt changelog

          | Report | Version |
          | --- | --- |
          """);
    }
    Files.writeString(
        file,
        "| " + reportFile + " | " + version + " |\n",
        StandardCharsets.UTF_8,
        StandardOpenOption.APPEND);
  }

  private static String markdown(EvalReport report) {
    StringBuilder text = new StringBuilder();
    text.append("# Eval report\n\n");
    text.append("- Prompt version: ").append(report.promptVersion()).append('\n');
    text.append("- Judge: ").append(report.judge()).append('\n');
    text.append("- Pass rate: ").append(report.passRate().overall()).append('\n');
    text.append("- Retrieval hit at 1: ").append(report.retrievalHitAt1()).append('\n');
    text.append("- Retrieval hit at 5: ").append(report.retrievalHitAt5()).append('\n');
    text.append("- Latency p50 ms: ").append(report.latencyP50Ms()).append('\n');
    text.append("- Latency p95 ms: ").append(report.latencyP95Ms()).append('\n');
    text.append("- Prompt tokens: ").append(report.promptTokens()).append('\n');
    text.append("- Completion tokens: ").append(report.completionTokens()).append('\n');
    text.append("- Cost usd: ").append(report.costUsd()).append('\n');
    text.append("- Diff: ").append(report.diff().isEmpty() ? "{}" : report.diff()).append("\n\n");
    text.append("## Pass rate by category\n\n");
    for (Map.Entry<String, String> entry : report.passRate().byCategory().entrySet()) {
      text.append("- ").append(entry.getKey()).append(": ").append(entry.getValue()).append('\n');
    }
    text.append("\n## Failing cases\n\n");
    if (report.failingCases().isEmpty()) {
      text.append("No failing case.\n");
      return text.toString();
    }
    for (FailingCase fail : report.failingCases()) {
      text.append("- ").append(fail.id()).append(": ").append(fail.reason()).append(". ").append(fail.trace()).append('\n');
    }
    return text.toString();
  }

  public static BigDecimal money(BigDecimal value) {
    return value == null ? BigDecimal.ZERO.setScale(6) : value.setScale(6);
  }
}
