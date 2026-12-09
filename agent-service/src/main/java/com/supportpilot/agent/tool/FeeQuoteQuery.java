package com.supportpilot.agent.tool;

import java.math.BigDecimal;
import org.springframework.ai.tool.annotation.ToolParam;

public record FeeQuoteQuery(
    @ToolParam(description = "The transaction type.", required = true) String type,
    @ToolParam(description = "The transaction amount.", required = true) BigDecimal amount,
    @ToolParam(description = "The optional destination country.", required = false) String destinationCountry) {}
