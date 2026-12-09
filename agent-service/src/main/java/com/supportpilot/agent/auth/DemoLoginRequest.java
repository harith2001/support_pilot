package com.supportpilot.agent.auth;

import jakarta.validation.constraints.NotBlank;

public record DemoLoginRequest(@NotBlank String customerId) {}
