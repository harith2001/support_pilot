package com.supportpilot.agent.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.supportpilot.agent.AbstractAgentPostgresTest;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MvcResult;

@ActiveProfiles(value = {"dev", "test"}, inheritProfiles = false)
class KbReindexTest extends AbstractAgentPostgresTest {

  @Autowired
  private EmbeddingModel embeddingModel;

  @Test
  void reindexWithoutJwtRebuildsTheSameCount() throws Exception {
    assertInstanceOf(DeterministicEmbeddingModel.class, embeddingModel);
    MvcResult first = reindexWithKey();
    int count = objectMapper.readTree(first.getResponse().getContentAsString()).get("chunks").asInt();
    assertTrue(count > 0);
    assertNull(first.getRequest().getHeader("Authorization"));
    MvcResult second = reindexWithKey();
    assertEquals(count, objectMapper.readTree(second.getResponse().getContentAsString()).get("chunks").asInt());
    assertNull(second.getRequest().getHeader("Authorization"));
  }

  @Test
  void reindexWithoutApiKeyReturns401() throws Exception {
    MvcResult missing = mockMvc.perform(post("/api/admin/kb/reindex"))
        .andExpect(status().isUnauthorized())
        .andReturn();
    assertUnauthorized(missing);
    MvcResult wrong = mockMvc.perform(post("/api/admin/kb/reindex").header("X-API-Key", "wrong-core-key"))
        .andExpect(status().isUnauthorized())
        .andReturn();
    assertUnauthorized(wrong);
  }

  private MvcResult reindexWithKey() throws Exception {
    return mockMvc.perform(post("/api/admin/kb/reindex").header("X-API-Key", "test-core-key"))
        .andExpect(status().isOk())
        .andReturn();
  }

  private void assertUnauthorized(MvcResult result) throws Exception {
    JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
    assertEquals("UNAUTHORIZED", body.get("error").asText());
    assertFalse(body.get("message").asText().isBlank());
    assertEquals(result.getResponse().getHeader("X-Trace-Id"), body.get("traceId").asText());
  }
}
