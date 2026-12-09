package com.supportpilot.agent.observability;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.supportpilot.agent.AbstractAgentPostgresTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles(value = {"dev", "test"}, inheritProfiles = false)
class TraceControllerTest extends AbstractAgentPostgresTest {

  @Autowired
  private JdbcClient jdbc;

  @Test
  void devProfileReturnsEmptyListAndHidesAnotherCustomer() throws Exception {
    UUID id = UUID.randomUUID();
    jdbc.sql("INSERT INTO agent.conversations (id, customer_id) VALUES (:id, 'C-1001')")
        .param("id", id)
        .update();
    String owner = login("C-1001");
    mockMvc.perform(get("/api/traces/" + id).header("Authorization", "Bearer " + owner))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$").isArray())
        .andExpect(jsonPath("$.length()").value(0));
    String other = login("C-1002");
    mockMvc.perform(get("/api/traces/" + id).header("Authorization", "Bearer " + other))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Conversation not found."));
  }
}
