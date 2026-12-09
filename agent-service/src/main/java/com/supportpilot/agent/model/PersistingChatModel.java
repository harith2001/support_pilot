package com.supportpilot.agent.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.supportpilot.agent.memory.MessageRepository;
import com.supportpilot.agent.memory.TurnContext;
import com.supportpilot.agent.tool.PersistingToolCallback;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import reactor.core.publisher.Flux;

public class PersistingChatModel implements ChatModel {

  private static final int MAX_ROUNDS = 8;

  private final ChatModel delegate;
  private final MessageRepository messages;
  private final ToolCallingManager toolCallingManager;
  private final ObjectMapper objectMapper;

  public PersistingChatModel(
      ChatModel delegate,
      MessageRepository messages,
      ToolCallingManager toolCallingManager,
      ObjectMapper objectMapper) {
    this.delegate = delegate;
    this.messages = messages;
    this.toolCallingManager = toolCallingManager;
    this.objectMapper = objectMapper;
  }

  public ChatModel delegate() {
    return delegate;
  }

  @Override
  public ChatResponse call(Prompt prompt) {
    return call(prompt, 1);
  }

  private ChatResponse call(Prompt prompt, int depth) {
    if (depth > MAX_ROUNDS) {
      throw new IllegalStateException("The tool loop is too long.");
    }
    ChatResponse response = delegate.call(prompt);
    if (response == null || response.getResult() == null || response.getResult().getOutput() == null) {
      return response;
    }
    AssistantMessage output = response.getResult().getOutput();
    if (!output.hasToolCalls()) {
      return response;
    }
    if (!TurnContext.isEmpty()) {
      messages.insertAssistantToolCall(
          TurnContext.conversationId(), blankToNull(output.getText()), toolCallsJson(output.getToolCalls()));
    }
    List<String> ids = output.getToolCalls().stream().map(AssistantMessage.ToolCall::id).toList();
    PersistingToolCallback.pushIds(ids);
    try {
      ToolExecutionResult executed = toolCallingManager.executeToolCalls(prompt, response);
      Prompt next = new Prompt(executed.conversationHistory(), prompt.getOptions());
      return call(next, depth + 1);
    } finally {
      PersistingToolCallback.clearIds();
    }
  }

  @Override
  public Flux<ChatResponse> stream(Prompt prompt) {
    return delegate.stream(prompt);
  }

  @Override
  public ChatOptions getDefaultOptions() {
    return delegate.getDefaultOptions();
  }

  private String toolCallsJson(List<AssistantMessage.ToolCall> toolCalls) {
    ArrayNode array = objectMapper.createArrayNode();
    for (AssistantMessage.ToolCall call : toolCalls) {
      ObjectNode node = array.addObject();
      node.put("id", call.id());
      node.put("type", call.type());
      node.put("name", call.name());
      node.put("arguments", call.arguments());
    }
    try {
      return objectMapper.writeValueAsString(array);
    } catch (Exception ex) {
      throw new IllegalStateException("The tool call JSON is invalid.", ex);
    }
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }
}
