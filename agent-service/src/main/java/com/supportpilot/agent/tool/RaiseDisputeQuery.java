package com.supportpilot.agent.tool;

import org.springframework.ai.tool.annotation.ToolParam;

public record RaiseDisputeQuery(
    @ToolParam(description = "The transaction id.", required = true) String transactionId,
    @ToolParam(description = "The reason for the dispute.", required = true) String reason) {}
