package com.supportpilot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class TicketIdempotencyIntegrationTest extends DevIntegrationTest {

  @BeforeEach
  void resetSeed() {
    seedService.reset();
  }

  @Test
  void sameKeyReturnsOneTicketAndADifferentSummaryConflicts() throws Exception {
    String body = """
        {"customerId":"C-1001","category":"GENERAL","summary":"Need a statement","idempotencyKey":"idem-ticket-1"}
        """;
    MvcResult created = mockMvc.perform(post("/api/v1/tickets")
            .header("X-API-Key", DEV_API_KEY)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isCreated())
        .andReturn();
    String id = com.jayway.jsonpath.JsonPath.read(
        created.getResponse().getContentAsString(), "$.id");

    mockMvc.perform(post("/api/v1/tickets")
            .header("X-API-Key", DEV_API_KEY)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id));

    assertEquals(1, keyCount("idem-ticket-1"));

    mockMvc.perform(post("/api/v1/tickets")
            .header("X-API-Key", DEV_API_KEY)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"customerId":"C-1001","category":"GENERAL","summary":"A different summary","idempotencyKey":"idem-ticket-1"}
                """))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value("IDEMPOTENCY_CONFLICT"))
        .andExpect(jsonPath("$.message").isNotEmpty())
        .andExpect(jsonPath("$.traceId").isNotEmpty());

    assertEquals(1, keyCount("idem-ticket-1"));
    mockMvc.perform(get("/api/v1/tickets/" + id).header("X-API-Key", DEV_API_KEY))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.summary").value("Need a statement"));
  }

  private int keyCount(String key) {
    return jdbc.sql("SELECT COUNT(*) FROM core.tickets WHERE idempotency_key = :key")
        .param("key", key)
        .query((rs, row) -> rs.getInt(1))
        .single();
  }
}
