package com.supportpilot.core.ticket;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateTicketRequest(
    @NotBlank String customerId,
    @NotBlank @Pattern(regexp = "DISPUTE|SIM|FRAUD|GENERAL|ESCALATION") String category,
    String priority,
    @NotBlank String summary,
    @NotBlank @Size(max = 64) String idempotencyKey) {}
