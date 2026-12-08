package com.supportpilot.core.account;

import java.math.BigDecimal;
import java.util.UUID;

public record AccountResponse(
    UUID id,
    String customerId,
    String currency,
    BigDecimal balance,
    BigDecimal dailyLimit,
    String status,
    int kycTier) {}
