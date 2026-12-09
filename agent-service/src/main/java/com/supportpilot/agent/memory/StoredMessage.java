package com.supportpilot.agent.memory;

import java.time.Instant;
import java.util.UUID;

public record StoredMessage(
    long id,
    UUID conversationId,
    String role,
    String content,
    String toolCallsJson,
    String toolCallId,
    Instant createdAt) {}
