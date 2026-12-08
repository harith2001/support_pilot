package com.supportpilot.core.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransactionResponse(
    UUID id,
    UUID accountId,
    String type,
    BigDecimal amount,
    BigDecimal fee,
    String counterparty,
    String memo,
    String status,
    String reference,
    Instant createdAt) {}
