package com.supportpilot.agent.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.agent.AbstractAgentPostgresTest;
import com.supportpilot.agent.chat.ChatService;
import com.supportpilot.agent.memory.MessageRepository;
import com.supportpilot.agent.model.PersistingChatModel;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MvcResult;
import reactor.core.publisher.Flux;

@Import(EmptySearchForcesUnknownTest.ConfidentModelConfig.class)
class EmptySearchForcesUnknownTest extends AbstractAgentPostgresTest {

  @Autowired
  private JdbcClient jdbc;

  @Autowired
  private KbIngestionService ingestion;

  @Autowired
  private ChatModel chatModel;

  @Autowired
  private ConfidentEmptySearchModel confidentModel;

  @BeforeEach
  void indexKnowledge() {
    jdbc.sql("DELETE FROM rag.kb_chunks").update();
    assertTrue(ingestion.ingestIfEmpty() > 0);
    KbSearchSession.clear();
    confidentModel.lastAnswer().set(null);
  }

  @Test
  void emptySearchReplacesAConfidentReply() throws Exception {
    assertInstanceOf(PersistingChatModel.class, chatModel);
    assertInstanceOf(
        ConfidentEmptySearchModel.class, ((PersistingChatModel) chatModel).delegate());
    String body = chat("What is the policy for a handset warranty?");
    assertEquals(ConfidentEmptySearchModel.CONFIDENT, confidentModel.lastAnswer().get());
    assertNotEquals(ChatService.UNKNOWN_ANSWER, ConfidentEmptySearchModel.CONFIDENT);
    int token = body.indexOf("event:token");
    int data = body.indexOf("data:", token);
    int end = body.indexOf('\n', data);
    String json = body.substring(data + "data:".length(), end).trim();
    assertEquals(ChatService.UNKNOWN_ANSWER, objectMapper.readTree(json).get("text").asText());
    assertFalse(body.contains("event:citation"));
    assertTrue(body.contains("event:done"));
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
    String conversationId = result.getResponse().getHeader("X-Conversation-Id");
    String stored = jdbc.sql("""
            SELECT content FROM agent.messages
            WHERE conversation_id = :id AND role = 'ASSISTANT' AND tool_calls_json IS NULL
            ORDER BY id DESC
            LIMIT 1
            """)
        .param("id", UUID.fromString(conversationId))
        .query(String.class)
        .single();
    assertEquals(ChatService.UNKNOWN_ANSWER, stored);
    return result.getResponse().getContentAsString();
  }

  @TestConfiguration
  static class ConfidentModelConfig {

    @Bean
    ConfidentEmptySearchModel confidentEmptySearchModel() {
      return new ConfidentEmptySearchModel();
    }

    @Bean
    @Primary
    ChatModel confidentChatModel(
        ConfidentEmptySearchModel model,
        MessageRepository messages,
        ToolCallingManager toolCallingManager,
        ObjectMapper objectMapper) {
      return new PersistingChatModel(model, messages, toolCallingManager, objectMapper);
    }
  }

  static final class ConfidentEmptySearchModel implements ChatModel {

    static final String CONFIDENT = "The handset cover lasts for one year.";

    private final AtomicReference<String> lastAnswer = new AtomicReference<>();

    AtomicReference<String> lastAnswer() {
      return lastAnswer;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
      Message latest = latestMessage(prompt);
      if (latest instanceof ToolResponseMessage toolResponse) {
        for (ToolResponseMessage.ToolResponse tool : toolResponse.getResponses()) {
          if ("search_knowledge_base".equals(tool.name())) {
            lastAnswer.set(CONFIDENT);
            return response(new AssistantMessage(CONFIDENT));
          }
        }
        return response(new AssistantMessage(toolText(toolResponse)));
      }
      String userText = latest instanceof UserMessage userMessage && userMessage.getText() != null
          ? userMessage.getText()
          : "";
      String lower = userText.toLowerCase(Locale.ROOT);
      if (lower.contains("policy") || lower.contains("fee")) {
        return response(new AssistantMessage(
            "",
            Map.of(),
            List.of(new AssistantMessage.ToolCall(
                "call-search-knowledge-base",
                "function",
                "search_knowledge_base",
                queryArguments(userText)))));
      }
      return response(new AssistantMessage("I can help with your account."));
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
      return Flux.just(call(prompt));
    }

    @Override
    public ChatOptions getDefaultOptions() {
      return DefaultToolCallingChatOptions.builder().internalToolExecutionEnabled(false).build();
    }

    private static String queryArguments(String userText) {
      String escaped = userText.replace("\\", "\\\\").replace("\"", "\\\"");
      return "{\"query\":\"" + escaped + "\"}";
    }

    private static ChatResponse response(AssistantMessage message) {
      return new ChatResponse(List.of(new Generation(message)));
    }

    private static Message latestMessage(Prompt prompt) {
      List<Message> instructions = prompt.getInstructions();
      if (instructions.isEmpty()) {
        return null;
      }
      return instructions.get(instructions.size() - 1);
    }

    private static String toolText(ToolResponseMessage toolResponse) {
      StringBuilder text = new StringBuilder();
      for (ToolResponseMessage.ToolResponse tool : toolResponse.getResponses()) {
        if (tool.responseData() != null) {
          text.append(tool.responseData());
        }
      }
      return text.toString();
    }
  }
}
