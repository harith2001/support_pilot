package com.supportpilot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class DisputeFlowIntegrationTest extends DevIntegrationTest {

  private static final String TRANSACTION_ID = "33333333-3333-3333-3333-333333320001";

  @BeforeEach
  void resetSeed() {
    seedService.reset();
  }

  @Test
  void identicalDisputesCreateOneTicketAndMarkTheTransaction() throws Exception {
    String body = """
        {"customerId":"C-1002","transactionId":"%s","reason":"Charged twice","idempotencyKey":"dispute-same-1"}
        """.formatted(TRANSACTION_ID);
    MvcResult created = mockMvc.perform(post("/api/v1/disputes")
            .header("X-API-Key", DEV_API_KEY)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.category").value("DISPUTE"))
        .andExpect(jsonPath("$.priority").value("NORMAL"))
        .andExpect(jsonPath("$.createdBy").value("AGENT"))
        .andReturn();
    String id = com.jayway.jsonpath.JsonPath.read(
        created.getResponse().getContentAsString(), "$.id");

    mockMvc.perform(post("/api/v1/disputes")
            .header("X-API-Key", DEV_API_KEY)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.category").value("DISPUTE"))
        .andExpect(jsonPath("$.priority").value("NORMAL"))
        .andExpect(jsonPath("$.createdBy").value("AGENT"));

    assertEquals(1, jdbc.sql("""
            SELECT COUNT(*)
            FROM core.tickets
            WHERE category = 'DISPUTE' AND idempotency_key = :key
            """)
        .param("key", "dispute-same-1")
        .query((rs, row) -> rs.getInt(1))
        .single());
    assertEquals("DISPUTED", jdbc.sql("SELECT status FROM core.transactions WHERE id = :id")
        .param("id", UUID.fromString(TRANSACTION_ID))
        .query((rs, row) -> rs.getString(1))
        .single());
  }
}
