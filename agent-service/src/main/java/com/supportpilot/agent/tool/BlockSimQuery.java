package com.supportpilot.agent.tool;

import org.springframework.ai.tool.annotation.ToolParam;

public record BlockSimQuery(
    @ToolParam(description = "The reason for the SIM block.", required = true) String reason) {}
