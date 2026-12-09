package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class ConversationHistoryTest extends AbstractAgentPostgresTest {

  @Test
  void ownerReadsHistoryAndOtherPathsFail() throws Exception {
    String ownerToken = login("C-1002");
    MvcResult async = mockMvc.perform(post("/api/chat")
            .header("Authorization", "Bearer " + ownerToken)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":\"hello\"}"))
        .andExpect(request().asyncStarted())
        .andReturn();
    MvcResult chat = mockMvc.perform(asyncDispatch(async)).andExpect(status().isOk()).andReturn();
    String conversationId = chat.getResponse().getHeader("X-Conversation-Id");

    MvcResult history = mockMvc.perform(get("/api/conversations/" + conversationId)
            .header("Authorization", "Bearer " + ownerToken))
        .andExpect(status().isOk())
        .andReturn();
    var body = objectMapper.readTree(history.getResponse().getContentAsString());
    assertEquals(conversationId, body.get("id").asText());
    assertEquals("C-1002", body.get("customerId").asText());
    assertEquals("USER", body.get("messages").get(0).get("role").asText());
    assertEquals("hello", body.get("messages").get(0).get("content").asText());
    assertEquals("ASSISTANT", body.get("messages").get(1).get("role").asText());
    assertTrue(body.get("messages").get(0).get("id").asLong() < body.get("messages").get(1).get("id").asLong());

    String otherToken = login("C-1001");
    MvcResult other = mockMvc.perform(get("/api/conversations/" + conversationId)
            .header("Authorization", "Bearer " + otherToken))
        .andExpect(status().isNotFound())
        .andReturn();
    assertEquals("Conversation not found.", objectMapper.readTree(other.getResponse().getContentAsString()).get("message").asText());

    MvcResult missing = mockMvc.perform(get("/api/conversations/" + UUID.randomUUID())
            .header("Authorization", "Bearer " + ownerToken))
        .andExpect(status().isNotFound())
        .andReturn();
    assertEquals("Conversation not found.", objectMapper.readTree(missing.getResponse().getContentAsString()).get("message").asText());

    mockMvc.perform(get("/api/conversations/" + conversationId)).andExpect(status().isUnauthorized());

    mockMvc.perform(get("/api/conversations/not-a-uuid").header("Authorization", "Bearer " + ownerToken))
        .andExpect(status().isBadRequest());
  }
}
