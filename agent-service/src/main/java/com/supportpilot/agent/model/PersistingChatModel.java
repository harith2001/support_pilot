package com.supportpilot.agent.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.agent.memory.MessageRepository;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingManager;
import reactor.core.publisher.Flux;

public class PersistingChatModel implements ChatModel {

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
    if (delegate == null || messages == null || toolCallingManager == null || objectMapper == null) {
      throw new IllegalStateException("The chat model is missing.");
    }
    return delegate.call(prompt);
  }

  @Override
  public Flux<ChatResponse> stream(Prompt prompt) {
    return delegate.stream(prompt);
  }

  @Override
  public ChatOptions getDefaultOptions() {
    return delegate.getDefaultOptions();
  }
}
