package com.supportpilot.agent.tool;

import org.springframework.ai.tool.annotation.ToolParam;

public record ListTransactionsQuery(
    @ToolParam(description = "Optional start instant in ISO-8601.", required = false) String fromDate,
    @ToolParam(description = "Optional end instant in ISO-8601.", required = false) String toDate,
    @ToolParam(description = "Optional transaction type.", required = false) String type,
    @ToolParam(description = "Optional maximum number of rows. The default is 10. Values above 50 become 50.", required = false)
        Integer limit) {}
