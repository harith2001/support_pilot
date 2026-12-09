package com.supportpilot.core.fee;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record FeeQuoteRequest(
    @NotBlank String customerId,
    @NotBlank String type,
    @NotNull BigDecimal amount,
    String destinationCountry) {}
