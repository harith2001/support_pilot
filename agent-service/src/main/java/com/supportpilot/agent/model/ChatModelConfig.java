package com.supportpilot.agent.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.agent.config.AgentProperties;
import com.supportpilot.agent.memory.MessageRepository;
import com.supportpilot.agent.prompt.SystemPrompt;
import com.supportpilot.agent.tool.KnowledgeTools;
import com.supportpilot.agent.tool.McpToolGateway;
import com.supportpilot.agent.tool.PersistingToolCallback;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.anthropic.api.AnthropicApi;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.tool.DefaultToolCallingChatOptions;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ChatModelConfig {

  @Bean
  ToolCallingManager toolCallingManager() {
    return DefaultToolCallingManager.builder().build();
  }

  @Bean
  List<ToolCallback> toolCallbacks(
      McpToolGateway gateway, KnowledgeTools knowledgeTools, MessageRepository messages) {
    List<ToolCallback> callbacks = new ArrayList<>();
    ToolCallback[] knowledge = MethodToolCallbackProvider.builder()
        .toolObjects(knowledgeTools)
        .build()
        .getToolCallbacks();
    for (ToolCallback callback : knowledge) {
      callbacks.add(new PersistingToolCallback(callback, messages));
    }
    for (ToolCallback callback : gateway.pinned()) {
      callbacks.add(new PersistingToolCallback(callback, messages));
    }
    return callbacks;
  }

  @Bean
  ChatModel chatModel(
      AgentProperties properties,
      MessageRepository messages,
      ToolCallingManager toolCallingManager,
      ObjectMapper objectMapper) {
    ChatModel selected = select(properties);
    return new PersistingChatModel(selected, messages, toolCallingManager, objectMapper);
  }

  @Bean
  ChatClient chatClient(ChatModel chatModel, SystemPrompt systemPrompt, List<ToolCallback> toolCallbacks) {
    return ChatClient.builder(chatModel)
        .defaultSystem(systemPrompt.text())
        .defaultToolCallbacks(toolCallbacks)
        .defaultToolContext(Map.of("source", "agent"))
        .defaultOptions(DefaultToolCallingChatOptions.builder().internalToolExecutionEnabled(false).build())
        .build();
  }

  private static ChatModel select(AgentProperties properties) {
    if (properties.llmApiKey() == null || properties.llmApiKey().isBlank()) {
      return new StubChatModel();
    }
    if ("openai".equals(properties.llmProvider())) {
      return OpenAiChatModel.builder()
          .openAiApi(openAiApi(properties.llmApiKey(), properties.llmBaseUrl()))
          .defaultOptions(openAiOptions(properties.llmModel()))
          .build();
    }
    return AnthropicChatModel.builder()
        .anthropicApi(AnthropicApi.builder().apiKey(properties.llmApiKey()).build())
        .defaultOptions(anthropicOptions(properties.llmModel()))
        .build();
  }

  public static OpenAiApi openAiApi(String apiKey, String baseUrl) {
    OpenAiApi.Builder builder = OpenAiApi.builder().apiKey(apiKey);
    if (baseUrl != null && !baseUrl.isBlank()) {
      builder.baseUrl(baseUrl);
    }
    return builder.build();
  }

  public static OpenAiChatOptions openAiOptions(String model) {
    return OpenAiChatOptions.builder()
        .model(model)
        .internalToolExecutionEnabled(false)
        .build();
  }

  public static AnthropicChatOptions anthropicOptions(String model) {
    return AnthropicChatOptions.builder()
        .model(model)
        .maxTokens(1024)
        .internalToolExecutionEnabled(false)
        .build();
  }
}
