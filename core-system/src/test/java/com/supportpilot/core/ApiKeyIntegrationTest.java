package com.supportpilot.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

class ApiKeyIntegrationTest extends DevIntegrationTest {

  @BeforeEach
  void resetSeed() {
    seedService.reset();
  }

  @Test
  void missingHeaderReturns401() throws Exception {
    MvcResult result = mockMvc.perform(get("/api/v1/customers/C-1002/accounts"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
        .andExpect(jsonPath("$.message").value("API key is missing or invalid."))
        .andExpect(jsonPath("$.traceId").isNotEmpty())
        .andReturn();
    assertFalse(result.getResponse().getContentAsString().contains(DEV_API_KEY));
  }

  @Test
  void wrongHeaderReturns401WithoutTheKey() throws Exception {
    String wrongKey = "not-the-real-key";
    MvcResult result = mockMvc.perform(get("/api/v1/customers/C-1002/accounts")
            .header("X-API-Key", wrongKey))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
        .andExpect(jsonPath("$.message").value("API key is missing or invalid."))
        .andExpect(jsonPath("$.traceId").isNotEmpty())
        .andReturn();
    String body = result.getResponse().getContentAsString();
    assertFalse(body.contains(wrongKey));
    assertFalse(body.contains(DEV_API_KEY));
  }

  @Test
  void validDevKeyReturns200() throws Exception {
    mockMvc.perform(get("/api/v1/customers/C-1002/accounts").header("X-API-Key", DEV_API_KEY))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].customerId").value("C-1002"))
        .andExpect(jsonPath("$[0].id").value("11111111-1111-1111-1111-111111111002"));
  }
}
