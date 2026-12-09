package com.supportpilot.agent.chat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

public record MessageResponse(
    long id,
    String role,
    String content,
    JsonNode toolCallsJson,
    String toolCallId,
    Instant createdAt) {}
