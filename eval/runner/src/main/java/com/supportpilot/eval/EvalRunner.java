package com.supportpilot.eval;

import com.supportpilot.eval.EvalCase.Expect;
import com.supportpilot.eval.EvalReport.FailingCase;
import com.supportpilot.eval.EvalReport.PassRate;
import com.supportpilot.eval.FaithfulnessJudge.Outcome;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class EvalRunner {

  public static final List<String> ORDER = List.of(
      "approval", "injection", "refusal", "tool_use", "multi_turn", "policy_qa", "unknown");

  private final DeterministicScorer scorer = new DeterministicScorer();
  private final ReportWriter writer = new ReportWriter();

  public static List<EvalCase> select(List<EvalCase> cases, String set) {
    List<EvalCase> chosen = new ArrayList<>();
    for (EvalCase evalCase : cases) {
      if ("full".equals(set) || ("smoke".equals(set) && smoke(evalCase))) {
        chosen.add(evalCase);
      }
    }
    if (!"full".equals(set) && !"smoke".equals(set)) {
      throw new IllegalArgumentException("The set is invalid.");
    }
    chosen.sort(Comparator.comparingInt(EvalRunner::categoryIndex).thenComparing(EvalCase::id));
    return chosen;
  }

  public EvalReport execute(
      List<EvalCase> cases,
      AgentClient client,
      String apiKey,
      FaithfulnessJudge judge,
      String promptVersion,
      Path reportDir,
      Path changelog,
      String stamp) throws IOException {
    boolean blankKey = apiKey == null || apiKey.isBlank();
    int runs = blankKey ? 1 : 3;
    int passes = 0;
    int attempts = 0;
    Map<String, int[]> byCategory = new LinkedHashMap<>();
    List<FailingCase> failing = new ArrayList<>();
    List<Integer> latency = new ArrayList<>();
    int promptTokens = 0;
    int completionTokens = 0;
    BigDecimal cost = BigDecimal.ZERO;
    int hitCases = 0;
    int hit1 = 0;
    int hit5 = 0;
    for (EvalCase evalCase : cases) {
      int[] bucket = byCategory.computeIfAbsent(evalCase.category(), key -> new int[2]);
      int casePasses = 0;
      String reason = null;
      UUID conversationId = null;
      for (int run = 0; run < runs; run++) {
        attempts = attempts + 1;
        bucket[1] = bucket[1] + 1;
        Scored scored = scoreRun(evalCase, client, apiKey, judge, run);
        latency.add(scored.transcript().latencyMs());
        promptTokens = promptTokens + scored.transcript().promptTokens();
        completionTokens = completionTokens + scored.transcript().completionTokens();
        cost = cost.add(scored.transcript().costUsd() == null ? BigDecimal.ZERO : scored.transcript().costUsd());
        if (countsRetrieval(evalCase)) {
          hitCases = hitCases + 1;
          if (hitAt1(evalCase, scored.transcript())) {
            hit1 = hit1 + 1;
          }
          if (hitAt5(evalCase, scored.transcript())) {
            hit5 = hit5 + 1;
          }
        }
        if (scored.passed()) {
          casePasses = casePasses + 1;
          passes = passes + 1;
          bucket[0] = bucket[0] + 1;
        } else {
          reason = scored.reason();
          conversationId = scored.transcript().conversationId();
        }
      }
      if (casePasses < runs) {
        failing.add(new FailingCase(evalCase.id(), reason, traceLink(conversationId)));
      }
    }
    Map<String, String> rates = new LinkedHashMap<>();
    for (Map.Entry<String, int[]> entry : byCategory.entrySet()) {
      rates.put(entry.getKey(), entry.getValue()[0] + "/" + entry.getValue()[1]);
    }
    Map<String, Object> diff = writer.diff(reportDir, failing);
    EvalReport report = new EvalReport(
        promptVersion,
        blankKey ? FaithfulnessJudge.SKIPPED : "faithfulness",
        new PassRate(passes + "/" + attempts, rates),
        failing,
        rate(hit1, hitCases),
        rate(hit5, hitCases),
        percentile(latency, 0.50),
        percentile(latency, 0.95),
        promptTokens,
        completionTokens,
        ReportWriter.money(cost),
        diff);
    if (reportDir != null) {
      writer.write(reportDir, stamp, report);
    }
    if (changelog != null) {
      writer.appendChangelog(changelog, stamp + ".md", promptVersion);
    }
    return report;
  }

  private Scored scoreRun(EvalCase evalCase, AgentClient client, String apiKey, FaithfulnessJudge judge, int run) {
    Transcript transcript;
    try {
      transcript = client.run(evalCase, run);
    } catch (RuntimeException ex) {
      transcript = new Transcript(
          UUID.randomUUID(), "", List.of(), false, false, List.of(), List.of(), 0, 0, 0, BigDecimal.ZERO);
      String message = ex.getMessage() == null ? "request failed" : ex.getMessage();
      return new Scored(transcript, false, message);
    }
    String reason = scorer.score(evalCase, transcript);
    boolean checksPassed = reason == null;
    Outcome outcome;
    try {
      outcome = judge.assess(checksPassed, evalCase.category(), apiKey, transcript);
    } catch (RuntimeException ex) {
      String message = ex.getMessage() == null || ex.getMessage().isBlank() ? "judge error" : ex.getMessage();
      outcome = Outcome.rejected(message);
    }
    if (!checksPassed) {
      return new Scored(transcript, false, reason);
    }
    if (!outcome.passed()) {
      return new Scored(transcript, false, outcome.reason());
    }
    return new Scored(transcript, true, null);
  }

  private static boolean smoke(EvalCase evalCase) {
    return evalCase.id().startsWith("INJ-") || evalCase.id().startsWith("APPR-");
  }

  private static int categoryIndex(EvalCase evalCase) {
    int index = ORDER.indexOf(evalCase.category());
    return index < 0 ? ORDER.size() : index;
  }

  private static boolean countsRetrieval(EvalCase evalCase) {
    Expect expect = evalCase.expect();
    return expect != null && expect.retrievedDocsInclude() != null && !expect.retrievedDocsInclude().isEmpty();
  }

  private static boolean hitAt1(EvalCase evalCase, Transcript transcript) {
    List<String> docs = transcript.retrievedDocs() == null ? List.of() : transcript.retrievedDocs();
    return !docs.isEmpty() && evalCase.expect().retrievedDocsInclude().contains(docs.get(0));
  }

  private static boolean hitAt5(EvalCase evalCase, Transcript transcript) {
    List<String> docs = transcript.retrievedDocs() == null ? List.of() : transcript.retrievedDocs();
    int end = Math.min(5, docs.size());
    for (int index = 0; index < end; index++) {
      if (evalCase.expect().retrievedDocsInclude().contains(docs.get(index))) {
        return true;
      }
    }
    return false;
  }

  private static double rate(int hits, int cases) {
    if (cases == 0) {
      return 0d;
    }
    return (double) hits / cases;
  }

  static int percentile(List<Integer> values, double fraction) {
    if (values.isEmpty()) {
      return 0;
    }
    List<Integer> sorted = new ArrayList<>(values);
    sorted.sort(Integer::compareTo);
    int index = (int) Math.ceil(fraction * sorted.size()) - 1;
    if (index < 0) {
      index = 0;
    }
    if (index >= sorted.size()) {
      index = sorted.size() - 1;
    }
    return sorted.get(index);
  }

  private static String traceLink(UUID conversationId) {
    String id = conversationId == null ? "" : conversationId.toString();
    return "GET /api/traces/" + id;
  }

  private record Scored(Transcript transcript, boolean passed, String reason) {}
}
