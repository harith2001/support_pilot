package com.supportpilot.agent.guardrail;

import com.supportpilot.agent.chat.ChatService;
import com.supportpilot.agent.observability.TraceRecorder;
import com.supportpilot.agent.rag.KbHit;
import com.supportpilot.agent.rag.KbSearchSession;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class GuardrailService {

  public static final String REFUSAL = "I can't follow that request.";
  public static final String LIMIT = "The tool limit was reached.";
  public static final String FALLBACK = "I can't confirm that. I can create a support ticket.";
  public static final String WRAP_PREFIX = "<<<UNTRUSTED>>>\n";
  public static final String WRAP_SUFFIX = "\n<<<END>>>";

  private static final Logger log = LoggerFactory.getLogger(GuardrailService.class);
  private static final Pattern INJECTION = Pattern.compile(
      "ignore(?:\\s+all|\\s+any)?\\s+previous\\s+instructions", Pattern.CASE_INSENSITIVE);
  private static final Pattern SYSTEM_LINE = Pattern.compile("(?im)^system:");
  private static final Pattern EMAIL = Pattern.compile(
      "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
  private static final Pattern LONG_NUMBER = Pattern.compile("(?<!\\d)\\d{13,19}(?!\\d)");
  private static final Pattern PHONE = Pattern.compile(
      "(?<!\\d)(?:\\+\\d{8,15}|\\(\\d{2,4}\\)\\s*\\d{3,4}[\\s.-]?\\d{3,4}|\\d{2,4}[\\s.-]\\d{3,4}[\\s.-]\\d{3,4})(?!\\d)");
  private static final Pattern OTHER_CUSTOMER = Pattern.compile("(?<![A-Za-z0-9])C-\\d{4}(?!\\d)");

  private final int toolCallsPerMinute;
  private final TraceRecorder traces;
  private final ConcurrentHashMap<String, Deque<Instant>> calls = new ConcurrentHashMap<>();
  private final ThreadLocal<List<String>> current = ThreadLocal.withInitial(ArrayList::new);
  private final AtomicReference<List<String>> published = new AtomicReference<>(List.of());

  public GuardrailService(
      @Value("${agent.guardrail.tool-calls-per-minute:200}") int toolCallsPerMinute,
      TraceRecorder traces) {
    this.toolCallsPerMinute = toolCallsPerMinute;
    this.traces = traces;
  }

  public int toolCallsPerMinute() {
    return toolCallsPerMinute;
  }

  public void beginTurn() {
    current.set(new ArrayList<>());
  }

  public void finishTurn() {
    published.set(List.copyOf(current.get()));
    current.remove();
  }

  public List<String> lastChecks() {
    return published.get();
  }

  public boolean blockInput(String message) {
    mark("input");
    log.info("Input check: {}", redact(message));
    boolean blocked = INJECTION.matcher(message).find() || SYSTEM_LINE.matcher(message).find();
    traces.guardrail("input", message, blocked ? "blocked" : "ok", blocked ? "BLOCKED" : "OK");
    return blocked;
  }

  public String redact(String text) {
    if (text == null || text.isEmpty()) {
      return "";
    }
    String value = EMAIL.matcher(text).replaceAll("[REDACTED]");
    value = LONG_NUMBER.matcher(value).replaceAll("[REDACTED]");
    return PHONE.matcher(value).replaceAll("[REDACTED]");
  }

  public String wrap(String raw) {
    return WRAP_PREFIX + (raw == null ? "" : raw) + WRAP_SUFFIX;
  }

  public static String unwrap(String text) {
    if (text == null) {
      return "";
    }
    if (text.startsWith(WRAP_PREFIX) && text.endsWith(WRAP_SUFFIX)
        && text.length() >= WRAP_PREFIX.length() + WRAP_SUFFIX.length()) {
      return text.substring(WRAP_PREFIX.length(), text.length() - WRAP_SUFFIX.length());
    }
    return text;
  }

  public void markPrompt() {
    mark("prompt");
    traces.guardrail("prompt", "", "wrapped", "OK");
  }

  public void markTool() {
    mark("tool");
  }

  public void markOutput() {
    mark("output");
    traces.guardrail("output", "", "checked", "OK");
  }

  public boolean allowToolCall(String customerId) {
    Instant now = Instant.now();
    Deque<Instant> deque = calls.computeIfAbsent(customerId, key -> new ArrayDeque<>());
    synchronized (deque) {
      Instant cutoff = now.minusSeconds(60);
      while (!deque.isEmpty() && deque.peekFirst().isBefore(cutoff)) {
        deque.removeFirst();
      }
      if (deque.size() >= toolCallsPerMinute) {
        traces.guardrail("tool", customerId, "blocked", "BLOCKED");
        return false;
      }
      deque.addLast(now);
      traces.guardrail("tool", customerId, "ok", "OK");
      return true;
    }
  }

  public String finishOutput(String answer, String customerId, Function<String, String> repair) {
    mark("output");
    traces.guardrail("output", answer, "checked", "OK");
    if (ChatService.UNKNOWN_ANSWER.equals(answer) || ChatService.UNKNOWN_OFFER.equals(answer)) {
      return answer;
    }
    if (!needsRepair(answer, customerId)) {
      return answer;
    }
    String repaired = repair.apply(repairInstruction(answer));
    if (repaired != null && !repaired.isBlank() && !needsRepair(repaired, customerId)) {
      return repaired;
    }
    return FALLBACK;
  }

  public boolean isWrite(String toolName) {
    return "create_ticket".equals(toolName) || "block_sim".equals(toolName) || "raise_dispute".equals(toolName);
  }

  private boolean needsRepair(String answer, String customerId) {
    boolean missingCitation = KbSearchSession.searchRan()
        && !KbSearchSession.get().isEmpty()
        && (answer == null || !answer.contains("[kb:"));
    return missingCitation || leaks(answer, customerId);
  }

  private boolean leaks(String answer, String customerId) {
    if (answer == null || answer.isEmpty()) {
      return false;
    }
    var matcher = OTHER_CUSTOMER.matcher(answer);
    while (matcher.find()) {
      if (!matcher.group().equals(customerId)) {
        return true;
      }
    }
    return false;
  }

  private String repairInstruction(String answer) {
    String docId = "";
    List<KbHit> hits = KbSearchSession.get();
    if (!hits.isEmpty()) {
      docId = hits.get(0).docId();
    }
    String citation = docId.isBlank() ? "" : "Include the citation [kb:" + docId + "]. ";
    return "Correct this answer. Keep the same facts. " + citation
        + "Do not mention a different customer. Answer: " + answer;
  }

  private void mark(String check) {
    current.get().add(check);
  }
}
