package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.supportpilot.agent.memory.ConversationRepository;
import com.supportpilot.agent.memory.MessageRepository;
import com.supportpilot.agent.model.PersistingChatModel;
import com.supportpilot.agent.model.StubChatModel;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class MemoryWindowTest extends AbstractAgentPostgresTest {

  @Autowired
  private ConversationRepository conversations;

  @Autowired
  private MessageRepository messages;

  @Autowired
  private ChatModel chatModel;

  @Test
  void modelReceivesTheNewestTwentyMessages() throws Exception {
    UUID conversationId = conversations.insert("C-1002").id();
    for (int index = 1; index <= 24; index++) {
      String text = "memory-row-%02d".formatted(index);
      if (index % 2 == 0) {
        messages.insertAssistant(conversationId, text);
      } else {
        messages.insertUser(conversationId, text);
      }
    }
    String token = login("C-1002");
    MvcResult async = mockMvc.perform(post("/api/chat")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"conversationId\":\"" + conversationId + "\",\"message\":\"memory-row-25\"}"))
        .andExpect(request().asyncStarted())
        .andReturn();
    mockMvc.perform(asyncDispatch(async)).andExpect(status().isOk());

    StubChatModel stub = (StubChatModel) ((PersistingChatModel) chatModel).delegate();
    List<Message> instructions = stub.lastPrompt().getInstructions();
    long conversationMessages = instructions.stream().filter(message -> !(message instanceof SystemMessage)).count();
    assertEquals(20, conversationMessages);
    assertTrue(instructions.stream().noneMatch(message -> contains(message, "memory-row-01")));
    assertTrue(instructions.stream().anyMatch(message -> contains(message, "memory-row-25")));
    assertTrue(instructions.stream().anyMatch(message -> message instanceof SystemMessage));
  }

  private static boolean contains(Message message, String text) {
    return message.getText() != null && message.getText().contains(text);
  }
}
