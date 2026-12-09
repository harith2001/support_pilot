package com.supportpilot.core.fee;

import com.supportpilot.core.web.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class FeeService {

  private static final BigDecimal ZERO = new BigDecimal("0.00");
  private static final BigDecimal HUNDRED = new BigDecimal("100");

  private final JdbcClient jdbc;

  public FeeService(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public FeeQuoteResponse quote(FeeQuoteRequest request) {
    Integer kycTier = jdbc.sql("SELECT kyc_tier FROM core.customers WHERE id = :id")
        .param("id", request.customerId())
        .query((rs, row) -> rs.getInt("kyc_tier"))
        .optional()
        .orElse(null);
    if (kycTier == null) {
      throw ApiException.notFound("Customer not found.");
    }
    Optional<Rule> rule = jdbc.sql("""
            SELECT flat_fee, percent_fee
            FROM core.fee_rules
            WHERE tx_type = :type
              AND kyc_tier = :kycTier
              AND min_amount <= :amount
              AND max_amount >= :amount
            ORDER BY id ASC
            LIMIT 1
            """)
        .param("type", request.type())
        .param("kycTier", kycTier)
        .param("amount", request.amount())
        .query((rs, row) -> new Rule(rs.getBigDecimal("flat_fee"), rs.getBigDecimal("percent_fee")))
        .optional();
    if (rule.isEmpty()) {
      return new FeeQuoteResponse(false, ZERO, ZERO, ZERO);
    }
    Rule matched = rule.get();
    BigDecimal feeAmount = matched.flatFee()
        .add(request.amount().multiply(matched.percentFee()).divide(HUNDRED, 2, RoundingMode.HALF_UP))
        .setScale(2, RoundingMode.HALF_UP);
    return new FeeQuoteResponse(true, matched.flatFee(), matched.percentFee(), feeAmount);
  }

  private record Rule(BigDecimal flatFee, BigDecimal percentFee) {}
}
