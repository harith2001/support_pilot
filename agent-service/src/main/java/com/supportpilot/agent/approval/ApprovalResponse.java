package com.supportpilot.agent.approval;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.supportpilot.agent.rag.Citation;
import java.util.UUID;

public record ApprovalResponse(
    UUID approvalId,
    String status,
    String message,
    @JsonInclude(JsonInclude.Include.ALWAYS) Citation citation) {}
