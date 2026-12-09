package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.supportpilot.agent.model.ChatModelConfig;
import com.supportpilot.agent.model.PersistingChatModel;
import com.supportpilot.agent.model.StubChatModel;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MvcResult;

class ManualToolLoopTest extends AbstractAgentPostgresTest {

  @Autowired
  private ChatModel chatModel;

  @Autowired
  private JdbcClient jdbc;

  @Test
  void providerOptionsDisableInternalToolExecution() {
    StubChatModel stub = (StubChatModel) ((PersistingChatModel) chatModel).delegate();
    assertEquals(Boolean.FALSE, ((ToolCallingChatOptions) stub.getDefaultOptions()).getInternalToolExecutionEnabled());
    assertEquals(Boolean.FALSE, ChatModelConfig.openAiOptions("gpt-test").getInternalToolExecutionEnabled());
    assertEquals(Boolean.FALSE, ChatModelConfig.anthropicOptions("claude-test").getInternalToolExecutionEnabled());
  }

  @Test
  void sevenToolCallsStopAtSix() throws Exception {
    String token = login("C-1002");
    MvcResult async = mockMvc.perform(post("/api/chat")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":\"seven tool calls\"}"))
        .andExpect(request().asyncStarted())
        .andReturn();
    MvcResult result = mockMvc.perform(asyncDispatch(async)).andExpect(status().isOk()).andReturn();
    String body = result.getResponse().getContentAsString();
    assertFalse(body.contains("event:approval_required"));
    int tokenEvent = body.indexOf("event:token");
    int done = body.indexOf("event:done");
    assertTrue(tokenEvent >= 0 && done > tokenEvent);
    assertTrue(body.contains("The tool limit was reached."));

    for (int index = 0; index < 6; index++) {
      var request = takeCoreRequest();
      assertEquals("GET", request.getMethod());
      assertEquals("/api/v1/customers/C-1002/accounts", pathOnly(request));
    }
    assertNull(CORE.takeRequest(300, TimeUnit.MILLISECONDS));

    UUID conversationId = UUID.fromString(result.getResponse().getHeader("X-Conversation-Id"));
    String assistant = jdbc.sql("""
            SELECT content FROM agent.messages
            WHERE conversation_id = :id AND role = 'ASSISTANT' AND tool_calls_json IS NULL
            ORDER BY id DESC
            LIMIT 1
            """)
        .param("id", conversationId)
        .query((rs, row) -> rs.getString(1))
        .single();
    assertEquals("The tool limit was reached.", assistant);
    Integer audits = jdbc.sql("SELECT COUNT(*) FROM agent.audit_log WHERE conversation_id = :id")
        .param("id", conversationId)
        .query((rs, row) -> rs.getInt(1))
        .single();
    assertEquals(0, audits);

    StubChatModel stub = (StubChatModel) ((PersistingChatModel) chatModel).delegate();
    ChatOptions options = stub.lastPrompt().getOptions();
    assertInstanceOf(ToolCallingChatOptions.class, options);
    assertEquals(Boolean.FALSE, ((ToolCallingChatOptions) options).getInternalToolExecutionEnabled());
  }
}
