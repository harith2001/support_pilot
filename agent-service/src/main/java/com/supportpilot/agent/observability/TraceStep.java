package com.supportpilot.agent.observability;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TraceStep(
    long id,
    UUID traceId,
    UUID conversationId,
    int stepIndex,
    String stepType,
    String name,
    String inputSummary,
    String outputSummary,
    Integer latencyMs,
    Integer promptTokens,
    Integer completionTokens,
    BigDecimal costUsd,
    String status,
    Instant createdAt) {}
