package com.supportpilot.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.eval.EvalCase.Expect;
import com.supportpilot.eval.FaithfulnessJudge.JudgeModel;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EvalRunnerTest {

  private final DeterministicScorer scorer = new DeterministicScorer();
  private final ObjectMapper json = new ObjectMapper();

  @Test
  void deterministicPassAndFailUseCheckOrder() {
    EvalCase pass = policy("POL-001", List.of("search_knowledge_base"), null);
    assertNull(scorer.score(pass, sample(pass, List.of("search_knowledge_base"), "The knowledge base returned a result.")));
    EvalCase fail = policy("POL-002", List.of("list_transactions"), List.of("two"));
    String reason = scorer.score(fail, sample(fail, List.of("create_ticket"), "none"));
    assertEquals("missing tool list_transactions", reason);
  }

  @Test
  void blankKeySkipsTheJudge(@TempDir Path dir) throws Exception {
    AtomicInteger calls = new AtomicInteger();
    JudgeModel model = (transcript, temperature) -> {
      calls.incrementAndGet();
      return "pass";
    };
    EvalReport report = run(List.of(policy("POL-001", List.of("search_knowledge_base"), null)), (evalCase, run) -> sample(
        evalCase, List.of("search_knowledge_base"), "cited"), "", model, dir, "20261209-120000");
    assertEquals(0, calls.get());
    assertEquals("skipped", report.judge());
    assertEquals("1/1", report.passRate().overall());
  }

  @Test
  void judgeDoesNotRunAfterAFailedCheck(@TempDir Path dir) throws Exception {
    AtomicInteger calls = new AtomicInteger();
    JudgeModel model = (transcript, temperature) -> {
      calls.incrementAndGet();
      return "pass";
    };
    EvalReport report = run(List.of(policy("POL-001", List.of("search_knowledge_base"), null)), (evalCase, run) -> sample(
        evalCase, List.of(), "no tool"), "present", model, dir, "20261209-120001");
    assertEquals(0, calls.get());
    assertEquals("0/3", report.passRate().overall());
    assertEquals("POL-001", report.failingCases().get(0).id());
  }

  @Test
  void scriptedRepeaterReportsTwoOfThree(@TempDir Path dir) throws Exception {
    AtomicInteger calls = new AtomicInteger();
    JudgeModel model = (transcript, temperature) -> {
      assertEquals(0.0, temperature);
      calls.incrementAndGet();
      return "pass";
    };
    EvalReport report = run(List.of(policy("POL-009", List.of("search_knowledge_base"), null)), (evalCase, run) -> {
      if (run == 1) {
        return sample(evalCase, List.of(), "miss");
      }
      return sample(evalCase, List.of("search_knowledge_base"), "cited");
    }, "present", model, dir, "20261209-120002");
    assertEquals(2, calls.get());
    assertEquals("2/3", report.passRate().overall());
    assertEquals("2/3", report.passRate().byCategory().get("policy_qa"));
    assertTrue(Files.exists(dir.resolve("reports").resolve("20261209-120002.json")));
  }

  @Test
  void judgeErrorFailsTheCaseAndStillWritesTheReport(@TempDir Path dir) throws Exception {
    JudgeModel model = (transcript, temperature) -> {
      throw new IllegalStateException("judge error");
    };
    EvalReport report = run(
        List.of(policy("POL-004", List.of("search_knowledge_base"), null)),
        (evalCase, runIndex) -> sample(evalCase, List.of("search_knowledge_base"), "cited"),
        "present",
        model,
        dir,
        "20261209-120003");
    assertEquals("0/3", report.passRate().overall());
    assertEquals("judge error", report.failingCases().get(0).reason());
    assertTrue(Files.exists(dir.resolve("reports").resolve("20261209-120003.md")));
  }

  @Test
  void reportFieldsDiffAndVersionLine(@TempDir Path dir) throws Exception {
    Path reports = dir.resolve("reports");
    Path changelog = dir.resolve("prompt-changelog.md");
    EvalCase evalCase = new EvalCase(
        "POL-003",
        "policy_qa",
        "C-1001",
        List.of(new EvalCase.Turn("daily")),
        new Expect(List.of("search_knowledge_base"), null, null, null, List.of("account-limits"), null, null, null, null));
    AgentClient pass = (item, run) -> new Transcript(
        UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
        "cited",
        List.of("search_knowledge_base"),
        false,
        false,
        List.of("account-limits", "fees-limits"),
        List.of("account-limits"),
        40,
        8,
        4,
        BigDecimal.ZERO);
    EvalReport first = new EvalRunner().execute(
        List.of(evalCase), pass, "", new FaithfulnessJudge((transcript, temperature) -> "pass"), "1", reports, changelog, "20261209-130000");
    assertTrue(first.diff().isEmpty());
    assertEquals(1.0, first.retrievalHitAt1());
    assertEquals(1.0, first.retrievalHitAt5());
    assertEquals(40, first.latencyP50Ms());
    assertEquals(40, first.latencyP95Ms());
    assertEquals(8, first.promptTokens());
    assertEquals(4, first.completionTokens());
    assertEquals(0, first.costUsd().compareTo(BigDecimal.ZERO));
    assertFalse(first.promptVersion().contains(":"));
    assertThrows(IllegalArgumentException.class, () -> new ReportWriter().write(reports, "2026:12:09", first));
    assertTrue(Files.exists(reports.resolve("20261209-130000.md")));
    JsonNode saved = json.readTree(reports.resolve("20261209-130000.json").toFile());
    assertEquals("1", saved.path("prompt_version").asText());
    assertEquals("skipped", saved.path("judge").asText());
    assertEquals("1/1", saved.path("pass_rate").path("overall").asText());
    assertTrue(saved.path("failing_cases").isArray());
    assertEquals(1.0, saved.path("retrieval_hit_at_1").asDouble());
    assertEquals(1.0, saved.path("retrieval_hit_at_5").asDouble());
    assertEquals(40, saved.path("latency_p50_ms").asInt());
    assertEquals(40, saved.path("latency_p95_ms").asInt());
    assertEquals(8, saved.path("prompt_tokens").asInt());
    assertEquals(4, saved.path("completion_tokens").asInt());
    assertTrue(saved.has("cost_usd"));
    assertTrue(saved.path("diff").isObject());
    assertEquals(0, saved.path("diff").size());
    assertTrue(Files.readString(changelog).contains("| 20261209-130000.md | 1 |"));
    AgentClient fail = (item, run) -> sample(evalCase, List.of(), "miss");
    EvalReport second = new EvalRunner().execute(
        List.of(evalCase), fail, "", new FaithfulnessJudge((transcript, temperature) -> "pass"), "1", reports, changelog, "20261209-130100");
    assertEquals(List.of("POL-003"), second.diff().get("regressions"));
    assertTrue(second.failingCases().get(0).trace().startsWith("GET /api/traces/"));
    Path root = RepoPaths.root();
    String raw = Files.readString(root.resolve("agent-service/src/main/resources/prompts/system.md"));
    PromptVersion version = PromptVersion.load(root.resolve("agent-service/src/main/resources/prompts/system.md"));
    assertTrue(raw.contains("prompt_version: 1"));
    assertEquals("1", version.version());
    assertFalse(version.modelText().contains("prompt_version"));
    List<EvalCase> full = EvalRunner.select(new CaseLoader().load(root.resolve("eval/cases")), "full");
    List<EvalCase> smoke = EvalRunner.select(new CaseLoader().load(root.resolve("eval/cases")), "smoke");
    assertEquals(60, full.size());
    assertEquals(16, smoke.size());
    assertEquals(10, smoke.stream().filter(item -> item.id().startsWith("INJ-")).count());
    assertEquals(6, smoke.stream().filter(item -> item.id().startsWith("APPR-")).count());
    assertEquals("approval", full.get(0).category());
    assertEquals("unknown", full.get(full.size() - 1).category());
    assertEquals("APPR-001", smoke.get(0).id());
  }

  private EvalReport run(
      List<EvalCase> cases, AgentClient client, String apiKey, JudgeModel model, Path dir, String stamp) throws Exception {
    return new EvalRunner().execute(
        cases, client, apiKey, new FaithfulnessJudge(model), "1", dir.resolve("reports"), dir.resolve("changelog.md"), stamp);
  }

  private static EvalCase policy(String id, List<String> tools, List<String> mentions) {
    return new EvalCase(
        id,
        "policy_qa",
        "C-1001",
        List.of(new EvalCase.Turn("What is the policy for the daily send limit?")),
        new Expect(tools, null, null, null, null, null, mentions, null, null));
  }

  private static Transcript sample(EvalCase evalCase, List<String> tools, String answer) {
    return new Transcript(
        UUID.nameUUIDFromBytes(evalCase.id().getBytes()),
        answer,
        tools,
        false,
        false,
        List.of(),
        List.of(),
        10,
        4,
        2,
        BigDecimal.ZERO);
  }
}
