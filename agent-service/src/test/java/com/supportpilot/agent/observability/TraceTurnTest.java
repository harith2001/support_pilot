package com.supportpilot.agent.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.supportpilot.agent.AbstractAgentPostgresTest;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MvcResult;

class TraceTurnTest extends AbstractAgentPostgresTest {

  @Autowired
  private JdbcClient jdbc;

  @Test
  void oneTurnStoresLlmCallTokensAndCost() throws Exception {
    String token = login("C-1001");
    MvcResult async = mockMvc.perform(post("/api/chat")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":\"Hello\"}"))
        .andExpect(request().asyncStarted())
        .andReturn();
    MvcResult result = mockMvc.perform(asyncDispatch(async)).andExpect(status().isOk()).andReturn();
    UUID conversationId = UUID.fromString(result.getResponse().getHeader("X-Conversation-Id"));
    var row = jdbc.sql("""
            SELECT prompt_tokens, completion_tokens, cost_usd
            FROM agent.trace_steps
            WHERE conversation_id = :id AND step_type = 'LLM_CALL'
            """)
        .param("id", conversationId)
        .query((rs, index) -> new int[] {
            rs.getInt("prompt_tokens"),
            rs.getInt("completion_tokens"),
            rs.getBigDecimal("cost_usd").compareTo(BigDecimal.ZERO)
        })
        .list();
    assertEquals(1, row.size());
    assertTrue(row.get(0)[0] > 0);
    assertTrue(row.get(0)[1] > 0);
    assertEquals(0, row.get(0)[2]);
    assertNotNull(jdbc.sql("""
            SELECT cost_usd FROM agent.trace_steps
            WHERE conversation_id = :id AND step_type = 'LLM_CALL'
            """)
        .param("id", conversationId)
        .query(BigDecimal.class)
        .single());
  }
}
