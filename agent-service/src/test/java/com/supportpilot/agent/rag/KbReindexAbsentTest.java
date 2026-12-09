package com.supportpilot.agent.rag;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.supportpilot.agent.AbstractAgentPostgresTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

import static org.junit.jupiter.api.Assertions.assertTrue;

class KbReindexAbsentTest extends AbstractAgentPostgresTest {

  @Autowired
  private ApplicationContext context;

  @Test
  void reindexIsAbsentOnTheTestProfile() throws Exception {
    mockMvc.perform(post("/api/admin/kb/reindex")).andExpect(status().isNotFound());
    assertTrue(context.getBeansOfType(KbStartupIngestion.class).isEmpty());
  }
}
