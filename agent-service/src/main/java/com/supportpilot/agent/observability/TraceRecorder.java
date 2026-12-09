package com.supportpilot.agent.observability;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class TraceRecorder {

  static final int LIMIT = 500;

  private static final Pattern EMAIL = Pattern.compile(
      "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
  private static final Pattern LONG_NUMBER = Pattern.compile("(?<!\\d)\\d{13,19}(?!\\d)");
  private static final Pattern PHONE = Pattern.compile(
      "(?<!\\d)(?:\\+\\d{8,15}|\\(\\d{2,4}\\)\\s*\\d{3,4}[\\s.-]?\\d{3,4}|\\d{2,4}[\\s.-]\\d{3,4}[\\s.-]\\d{3,4})(?!\\d)");

  private final TraceRepository repository;
  private final CostCalculator costs;
  private final ThreadLocal<Turn> turn = new ThreadLocal<>();

  public TraceRecorder(TraceRepository repository, CostCalculator costs) {
    this.repository = repository;
    this.costs = costs;
  }

  public void begin(UUID conversationId) {
    turn.set(new Turn(UUID.randomUUID(), conversationId, new AtomicInteger()));
  }

  public void end() {
    turn.remove();
  }

  public void llm(String name, String input, String output, int promptTokens, int completionTokens, int latencyMs) {
    BigDecimal cost = costs.cost(promptTokens, completionTokens);
    write("LLM_CALL", name, input, output, latencyMs, promptTokens, completionTokens, cost, "OK");
  }

  public void tool(String name, String input, String output, int latencyMs, String status) {
    write("TOOL_CALL", name, input, output, latencyMs, null, null, null, status);
  }

  public void retrieval(String name, String input, String output, int latencyMs) {
    write("RETRIEVAL", name, input, output, latencyMs, null, null, null, "OK");
  }

  public void guardrail(String name, String input, String output, String status) {
    write("GUARDRAIL", name, input, output, null, null, null, null, status);
  }

  public void approval(String name, String input, String output) {
    write("APPROVAL", name, input, output, null, null, null, null, "OK");
  }

  private void write(
      String stepType,
      String name,
      String input,
      String output,
      Integer latencyMs,
      Integer promptTokens,
      Integer completionTokens,
      BigDecimal costUsd,
      String status) {
    Turn current = turn.get();
    if (current == null) {
      return;
    }
    String safeName = name == null || name.isBlank() ? "unknown" : name;
    if (safeName.length() > 80) {
      safeName = safeName.substring(0, 80);
    }
    repository.insert(
        current.traceId(),
        current.conversationId(),
        current.step().getAndIncrement(),
        stepType,
        safeName,
        summary(input),
        summary(output),
        latencyMs,
        promptTokens,
        completionTokens,
        costUsd,
        status);
  }

  static String summary(String text) {
    String value = redact(text == null ? "" : text);
    if (value.length() <= LIMIT) {
      return value;
    }
    return value.substring(0, LIMIT);
  }

  static String redact(String text) {
    String value = EMAIL.matcher(text).replaceAll("[REDACTED]");
    value = LONG_NUMBER.matcher(value).replaceAll("[REDACTED]");
    return PHONE.matcher(value).replaceAll("[REDACTED]");
  }

  private record Turn(UUID traceId, UUID conversationId, AtomicInteger step) {}
}
