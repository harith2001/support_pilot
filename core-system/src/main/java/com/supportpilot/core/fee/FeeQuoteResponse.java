package com.supportpilot.core.fee;

import java.math.BigDecimal;

public record FeeQuoteResponse(boolean matched, BigDecimal flatFee, BigDecimal percentFee, BigDecimal feeAmount) {}
