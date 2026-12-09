package com.supportpilot.agent.rag;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.supportpilot.agent.AbstractAgentPostgresTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MvcResult;

class CitationSseTest extends AbstractAgentPostgresTest {

  @Autowired
  private JdbcClient jdbc;

  @Autowired
  private KbIngestionService ingestion;

  @BeforeEach
  void indexKnowledge() {
    jdbc.sql("DELETE FROM rag.kb_chunks").update();
    assertTrue(ingestion.ingestIfEmpty() > 0);
    KbSearchSession.clear();
  }

  @Test
  void dailyLimitQuestionEmitsCitation() throws Exception {
    String body = chat("What is the policy for the daily send limit?");
    int token = body.indexOf("event:token");
    int citation = body.indexOf("event:citation");
    int done = body.indexOf("event:done");
    assertTrue(token >= 0 && citation > token && done > citation);
    assertTrue(body.contains("[kb:account-limits]"));
    assertTrue(body.contains("\"docId\":\"account-limits\""));
    assertTrue(body.contains("\"section\":\"Daily limit\""));
    assertTrue(body.contains("\"title\":\"Daily and monthly limits\""));
  }

  @Test
  void warrantyQuestionEmitsUnknownWithoutCitation() throws Exception {
    String body = chat("What is the policy for a handset warranty?");
    int token = body.indexOf("event:token");
    int done = body.indexOf("event:done");
    assertTrue(token >= 0 && done > token);
    assertTrue(body.contains("\"text\":\"I don't know. I can create a support ticket.\""));
    assertFalse(body.contains("event:citation"));
  }

  private String chat(String message) throws Exception {
    String token = login("C-1002");
    MvcResult async = mockMvc.perform(post("/api/chat")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":\"" + message + "\"}"))
        .andExpect(request().asyncStarted())
        .andReturn();
    MvcResult result = mockMvc.perform(asyncDispatch(async)).andExpect(status().isOk()).andReturn();
    return result.getResponse().getContentAsString();
  }
}
