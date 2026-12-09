package com.supportpilot.agent.tool;

import org.springframework.ai.tool.annotation.ToolParam;

public record CreateTicketQuery(
    @ToolParam(description = "The ticket category. Use DISPUTE, SIM, FRAUD, GENERAL, or ESCALATION.", required = true)
        String category,
    @ToolParam(description = "The ticket summary.", required = true) String summary,
    @ToolParam(description = "The optional priority. Use LOW, NORMAL, or HIGH.", required = false) String priority) {}
