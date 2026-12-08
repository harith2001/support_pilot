package com.supportpilot.core.sim;

import java.time.Instant;
import java.util.UUID;

public record SimResponse(
    UUID id,
    String customerId,
    String msisdn,
    String status,
    Instant blockedAt,
    String blockReason) {}
