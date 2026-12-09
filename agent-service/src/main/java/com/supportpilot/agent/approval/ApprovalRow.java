package com.supportpilot.agent.approval;

import java.time.Instant;
import java.util.UUID;

public record ApprovalRow(
    UUID id,
    UUID conversationId,
    String customerId,
    String toolName,
    String toolCallId,
    String argsJson,
    String argsHash,
    String summary,
    String status,
    Instant expiresAt,
    Instant decidedAt,
    Instant createdAt) {}
