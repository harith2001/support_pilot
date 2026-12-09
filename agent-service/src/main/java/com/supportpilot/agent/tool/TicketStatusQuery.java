package com.supportpilot.agent.tool;

import org.springframework.ai.tool.annotation.ToolParam;

public record TicketStatusQuery(
    @ToolParam(description = "The ticket id.", required = true) String ticketId) {}
