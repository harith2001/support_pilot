package com.supportpilot.agent.model;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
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
import reactor.core.publisher.Flux;

public class StubChatModel implements ChatModel {

  private final AtomicReference<Prompt> lastPrompt = new AtomicReference<>();

  @Override
  public ChatResponse call(Prompt prompt) {
    lastPrompt.set(prompt);
    Message latest = latestMessage(prompt);
    if (latest instanceof ToolResponseMessage toolResponse) {
      return response(new AssistantMessage(toolText(toolResponse)));
    }
    String userText = latest instanceof UserMessage userMessage && userMessage.getText() != null
        ? userMessage.getText()
        : "";
    if (userText.toLowerCase(Locale.ROOT).contains("transaction")) {
      AssistantMessage message = new AssistantMessage(
          "",
          Map.of(),
          List.of(new AssistantMessage.ToolCall(
              "call-list-transactions", "function", "list_transactions", "{}")));
      return response(message);
    }
    return response(new AssistantMessage("I can help with your account."));
  }

  @Override
  public Flux<ChatResponse> stream(Prompt prompt) {
    return Flux.just(call(prompt));
  }

  @Override
  public ChatOptions getDefaultOptions() {
    return DefaultToolCallingChatOptions.builder().internalToolExecutionEnabled(true).build();
  }

  public Prompt lastPrompt() {
    return lastPrompt.get();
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
    for (ToolResponseMessage.ToolResponse response : toolResponse.getResponses()) {
      if (response.responseData() != null) {
        text.append(response.responseData());
      }
    }
    return text.toString();
  }
}
