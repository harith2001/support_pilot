package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class ChatAuthTest extends AbstractAgentPostgresTest {

  @Test
  void chatRequiresABearerToken() throws Exception {
    MvcResult result = mockMvc.perform(post("/api/chat")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":\"hello\"}"))
        .andExpect(status().isUnauthorized())
        .andReturn();
    var body = objectMapper.readTree(result.getResponse().getContentAsString());
    assertEquals("UNAUTHORIZED", body.get("error").asText());
    assertEquals("The token is missing or invalid.", body.get("message").asText());
    assertEquals(result.getResponse().getHeader("X-Trace-Id"), body.get("traceId").asText());
  }

  @Test
  void demoLoginStaysOpenWithoutABearerToken() throws Exception {
    MvcResult result = mockMvc.perform(post("/api/auth/demo-login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"customerId\":\"C-1001\"}"))
        .andExpect(status().isOk())
        .andReturn();
    var body = objectMapper.readTree(result.getResponse().getContentAsString());
    assertEquals("Bearer", body.get("tokenType").asText());
    assertEquals(true, body.get("demo").asBoolean());
  }
}
