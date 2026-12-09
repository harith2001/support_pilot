package com.supportpilot.agent.chat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ConversationResponse(
    UUID id, String customerId, Instant createdAt, List<MessageResponse> messages) {}
