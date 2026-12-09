package com.supportpilot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class FeeQuoteIntegrationTest extends DevIntegrationTest {

  @BeforeEach
  void resetSeed() {
    seedService.reset();
  }

  @Test
  void noMatchingRuleReturnsZeroFees() throws Exception {
    assertEquals(0, countFeeRules());
    mockMvc.perform(post("/api/v1/fees/quote")
            .header("X-API-Key", DEV_API_KEY)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"customerId":"C-1002","type":"P2P","amount":25.50,"destinationCountry":"IN"}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.matched").value(false))
        .andExpect(jsonPath("$.flatFee").value(0))
        .andExpect(jsonPath("$.percentFee").value(0))
        .andExpect(jsonPath("$.feeAmount").value(0));
    assertEquals(0, countFeeRules());
  }

  private int countFeeRules() {
    return jdbc.sql("SELECT COUNT(*) FROM core.fee_rules").query((rs, row) -> rs.getInt(1)).single();
  }
}
