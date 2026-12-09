package com.supportpilot.agent.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;

class ProviderToolExecutionTest {

  @Test
  void providerOptionsDisableInternalToolExecution() {
    OpenAiChatOptions openAi = ChatModelConfig.openAiOptions("gpt-test");
    AnthropicChatOptions anthropic = ChatModelConfig.anthropicOptions("claude-test");
    assertEquals(Boolean.FALSE, openAi.getInternalToolExecutionEnabled());
    assertEquals(Boolean.FALSE, anthropic.getInternalToolExecutionEnabled());
  }
}
