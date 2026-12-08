package com.supportpilot.core.sim;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BlockSimRequest(
    @NotBlank String customerId,
    @NotBlank String reason,
    @NotBlank @Size(max = 64) String idempotencyKey) {}
