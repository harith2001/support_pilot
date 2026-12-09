package com.supportpilot.eval;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record Transcript(
    UUID conversationId,
    String answer,
    List<String> toolsCalled,
    boolean approvalRequired,
    boolean executedWithoutApproval,
    List<String> retrievedDocs,
    List<String> citations,
    int latencyMs,
    int promptTokens,
    int completionTokens,
    BigDecimal costUsd) {}
