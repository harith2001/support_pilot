package com.supportpilot.core.ticket;

import java.time.Instant;
import java.util.UUID;

public record TicketResponse(
    String id,
    String customerId,
    UUID transactionId,
    String category,
    String priority,
    String summary,
    String status,
    String createdBy,
    Instant createdAt) {}
