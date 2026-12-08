package com.supportpilot.core.ticket;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record DisputeRequest(
    @NotBlank String customerId,
    @NotNull UUID transactionId,
    @NotBlank String reason,
    @NotBlank @Size(max = 64) String idempotencyKey) {}
