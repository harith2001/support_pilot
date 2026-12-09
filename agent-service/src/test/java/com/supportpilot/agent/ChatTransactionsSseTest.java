package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.junit.jupiter.api.Assertions.assertFalse;

import com.supportpilot.agent.memory.MessageRepository;
import com.supportpilot.agent.memory.StoredMessage;
import com.supportpilot.agent.model.PersistingChatModel;
import com.supportpilot.agent.model.StubChatModel;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class ChatTransactionsSseTest extends AbstractAgentPostgresTest {

  @Autowired
  private MessageRepository messages;

  @Autowired
  private ChatModel chatModel;

  @Test
  void lastTransactionsStreamTheRawToolJson() throws Exception {
    String token = login("C-1002");
    MvcResult async = mockMvc.perform(post("/api/chat")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":\"what are my last transactions?\"}"))
        .andExpect(request().asyncStarted())
        .andReturn();
    MvcResult result = mockMvc.perform(asyncDispatch(async)).andExpect(status().isOk()).andReturn();

    String contentType = result.getResponse().getContentType();
    assertTrue(contentType.contains(MediaType.TEXT_EVENT_STREAM_VALUE));
    String body = result.getResponse().getContentAsString();
    assertTrue(body.contains("2500.00"));
    assertTrue(body.contains("BILL-C1002-DUP"));
    assertTrue(body.lastIndexOf("event:done") > body.lastIndexOf("event:token"));
    assertTrue(body.contains("event:done"));
    String traceId = result.getResponse().getHeader("X-Trace-Id");
    assertTrue(body.contains("\"traceId\":\"" + traceId + "\""));
    assertTrue(result.getResponse().getHeader("X-Conversation-Id") != null);

    RecordedRequest accounts = takeCoreRequest();
    assertEquals("GET", accounts.getMethod());
    assertEquals("/api/v1/customers/C-1002/accounts", pathOnly(accounts));
    assertEquals("test-core-key", accounts.getHeader("X-API-Key"));
    RecordedRequest transactions = takeCoreRequest();
    assertEquals(
        "/api/v1/accounts/11111111-1111-1111-1111-111111111002/transactions", pathOnly(transactions));
    assertEquals("10", queryParam(transactions, "limit"));
    assertEquals("test-core-key", transactions.getHeader("X-API-Key"));
    assertNull(CORE.takeRequest(200, TimeUnit.MILLISECONDS));

    UUID conversationId = UUID.fromString(result.getResponse().getHeader("X-Conversation-Id"));
    List<StoredMessage> rows = messages.history(conversationId);
    assertEquals(List.of("USER", "ASSISTANT", "TOOL", "ASSISTANT"), rows.stream().map(StoredMessage::role).toList());
    assertEquals("what are my last transactions?", rows.get(0).content());
    assertTrue(rows.get(1).toolCallsJson().contains("list_transactions"));
    assertTrue(rows.get(1).toolCallsJson().contains("call-list-transactions"));
    assertEquals("call-list-transactions", rows.get(2).toolCallId());
    assertEquals(TRANSACTIONS_BODY, rows.get(2).content());
    assertEquals(TRANSACTIONS_BODY, rows.get(3).content());
    assertNull(rows.get(3).toolCallsJson());
  }

  @Test
  void secondHelloDoesNotReplayTransactions() throws Exception {
    String token = login("C-1002");
    MvcResult firstAsync = mockMvc.perform(post("/api/chat")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":\"what are my last transactions?\"}"))
        .andExpect(request().asyncStarted())
        .andReturn();
    MvcResult first = mockMvc.perform(asyncDispatch(firstAsync)).andExpect(status().isOk()).andReturn();
    String firstBody = first.getResponse().getContentAsString();
    assertTrue(firstBody.contains("2500.00"));
    assertTrue(firstBody.contains("BILL-C1002-DUP"));
    assertTrue(firstBody.contains("event:token"));
    assertTrue(firstBody.lastIndexOf("event:done") > firstBody.lastIndexOf("event:token"));
    takeCoreRequest();
    takeCoreRequest();

    String conversationId = first.getResponse().getHeader("X-Conversation-Id");
    MvcResult secondAsync = mockMvc.perform(post("/api/chat")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"conversationId\":\"" + conversationId + "\",\"message\":\"hello\"}"))
        .andExpect(request().asyncStarted())
        .andReturn();
    MvcResult second = mockMvc.perform(asyncDispatch(secondAsync)).andExpect(status().isOk()).andReturn();
    String secondBody = second.getResponse().getContentAsString();
    assertTrue(secondBody.contains("I can help with your account."));
    assertTrue(secondBody.contains("event:token"));
    assertTrue(secondBody.contains("event:done"));

    List<StoredMessage> rows = messages.history(UUID.fromString(conversationId));
    assertEquals("ASSISTANT", rows.get(1).role());
    assertTrue(rows.get(1).toolCallsJson() != null && rows.get(1).toolCallsJson().contains("list_transactions"));
    assertEquals("TOOL", rows.get(2).role());
    assertTrue(rows.get(1).id() < rows.get(2).id());

    StubChatModel stub = (StubChatModel) ((PersistingChatModel) chatModel).delegate();
    List<Message> conversation = stub.lastPrompt().getInstructions().stream()
        .filter(message -> !(message instanceof SystemMessage))
        .toList();
    assertFalse(conversation.isEmpty());
    assertFalse(conversation.get(0) instanceof ToolResponseMessage);
    boolean sawToolCall = false;
    for (Message message : conversation) {
      if (message instanceof AssistantMessage assistant && assistant.hasToolCalls()) {
        sawToolCall = true;
      }
      if (message instanceof ToolResponseMessage) {
        assertTrue(sawToolCall);
      }
    }
  }
}
