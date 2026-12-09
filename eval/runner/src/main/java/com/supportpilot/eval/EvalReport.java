package com.supportpilot.eval;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record EvalReport(
    @JsonProperty("prompt_version") String promptVersion,
    String judge,
    @JsonProperty("pass_rate") PassRate passRate,
    @JsonProperty("failing_cases") List<FailingCase> failingCases,
    @JsonProperty("retrieval_hit_at_1") double retrievalHitAt1,
    @JsonProperty("retrieval_hit_at_5") double retrievalHitAt5,
    @JsonProperty("latency_p50_ms") int latencyP50Ms,
    @JsonProperty("latency_p95_ms") int latencyP95Ms,
    @JsonProperty("prompt_tokens") int promptTokens,
    @JsonProperty("completion_tokens") int completionTokens,
    @JsonProperty("cost_usd") BigDecimal costUsd,
    Map<String, Object> diff) {

  public record PassRate(String overall, @JsonProperty("by_category") Map<String, String> byCategory) {}

  public record FailingCase(String id, String reason, String trace) {}
}
