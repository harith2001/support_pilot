package com.supportpilot.agent.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CostCalculatorTest {

  @Test
  void stubEstimateUsesCharacterCountAndZeroPrice() {
    assertEquals(0, CostCalculator.tokens(null));
    assertEquals(0, CostCalculator.tokens(""));
    assertEquals(1, CostCalculator.tokens("a"));
    assertEquals(1, CostCalculator.tokens("abcd"));
    assertEquals(2, CostCalculator.tokens("abcde"));
    CostCalculator calculator = new CostCalculator("stub", BigDecimal.ZERO, BigDecimal.ZERO);
    assertEquals(0, calculator.cost(12, 8).compareTo(new BigDecimal("0.000000")));
  }

  @Test
  void unknownModelUsesDefaultPrice() {
    CostCalculator calculator = new CostCalculator(
        "missing-model", new BigDecimal("0.000001"), new BigDecimal("0.000002"));
    assertTrue(calculator.cost(4, 2).compareTo(BigDecimal.ZERO) > 0);
    assertEquals(0, calculator.cost(4, 2).compareTo(new BigDecimal("0.000008")));
  }
}
