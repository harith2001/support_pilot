package com.supportpilot.core;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class OwnershipIntegrationTest extends DevIntegrationTest {

  @BeforeEach
  void resetSeed() {
    seedService.reset();
  }

  @Test
  void wrongOwnerBlockReturns404() throws Exception {
    mockMvc.perform(post("/api/v1/sims/22222222-2222-2222-2222-222222222001/block")
            .header("X-API-Key", DEV_API_KEY)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"customerId":"C-1002","reason":"Lost phone","idempotencyKey":"own-block"}
                """))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").isNotEmpty())
        .andExpect(jsonPath("$.message").value("SIM not found."))
        .andExpect(jsonPath("$.traceId").isNotEmpty());
  }

  @Test
  void wrongOwnerDisputeReturns404() throws Exception {
    mockMvc.perform(post("/api/v1/disputes")
            .header("X-API-Key", DEV_API_KEY)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"customerId":"C-1001","transactionId":"33333333-3333-3333-3333-333333320001","reason":"Duplicate","idempotencyKey":"own-dispute"}
                """))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").isNotEmpty())
        .andExpect(jsonPath("$.message").value("Transaction not found."))
        .andExpect(jsonPath("$.traceId").isNotEmpty());
  }

  @Test
  void unknownSimReturns404() throws Exception {
    mockMvc.perform(post("/api/v1/sims/99999999-9999-9999-9999-999999999999/block")
            .header("X-API-Key", DEV_API_KEY)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"customerId":"C-1002","reason":"Lost phone","idempotencyKey":"unknown-sim"}
                """))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").isNotEmpty())
        .andExpect(jsonPath("$.message").value("SIM not found."))
        .andExpect(jsonPath("$.traceId").isNotEmpty());
  }
}
