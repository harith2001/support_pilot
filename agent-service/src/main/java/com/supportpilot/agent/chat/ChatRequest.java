package com.supportpilot.agent.chat;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ChatRequest(UUID conversationId, @NotBlank @Size(max = 4000) String message) {}
