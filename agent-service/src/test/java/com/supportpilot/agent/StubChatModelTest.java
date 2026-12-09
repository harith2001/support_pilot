package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.supportpilot.agent.model.StubChatModel;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;

class StubChatModelTest {

  private final StubChatModel model = new StubChatModel();

  @Test
  void helloRequestsNoTool() {
    ChatResponse response = model.call(new Prompt(new UserMessage("hello")));
    assertEquals("I can help with your account.", response.getResult().getOutput().getText());
    assertTrue(response.getResult().getOutput().getToolCalls().isEmpty());
  }

  @Test
  void transactionsRequestOneToolWithoutCustomerId() {
    ChatResponse response = model.call(new Prompt(new UserMessage("what are my last transactions?")));
    List<AssistantMessage.ToolCall> calls = response.getResult().getOutput().getToolCalls();
    assertEquals(1, calls.size());
    assertEquals("list_transactions", calls.get(0).name());
    assertEquals("call-list-transactions", calls.get(0).id());
    assertEquals("function", calls.get(0).type());
    assertEquals("{}", calls.get(0).arguments());
    assertFalse(calls.get(0).arguments().contains("customerId"));
  }

  @Test
  void existingToolResultRequestsNoSecondTool() {
    String toolText = "{\"amount\":2500.00,\"reference\":\"BILL-C1002-DUP\"}";
    Prompt prompt = new Prompt(List.of(
        new UserMessage("what are my last transactions?"),
        new AssistantMessage(
            "",
            Map.of(),
            List.of(new AssistantMessage.ToolCall(
                "call-list-transactions", "function", "list_transactions", "{}"))),
        new ToolResponseMessage(List.of(
            new ToolResponseMessage.ToolResponse("call-list-transactions", "list_transactions", toolText)))));
    ChatResponse response = model.call(prompt);
    assertEquals(toolText, response.getResult().getOutput().getText());
    assertTrue(response.getResult().getOutput().getToolCalls().isEmpty());
  }

  @Test
  void laterHelloIgnoresOlderToolResult() {
    Prompt prompt = historyThen(new UserMessage("hello"));
    ChatResponse response = model.call(prompt);
    assertEquals("I can help with your account.", response.getResult().getOutput().getText());
    assertTrue(response.getResult().getOutput().getToolCalls().isEmpty());
  }

  @Test
  void laterTransactionsIgnoreOlderToolResult() {
    Prompt prompt = historyThen(new UserMessage("what are my last transactions?"));
    List<AssistantMessage.ToolCall> calls = model.call(prompt).getResult().getOutput().getToolCalls();
    assertEquals(1, calls.size());
    assertEquals("list_transactions", calls.get(0).name());
    assertEquals("{}", calls.get(0).arguments());
    assertFalse(calls.get(0).arguments().contains("customerId"));
  }

  @Test
  void streamReturnsOneChunk() {
    ChatResponse chunk = model.stream(new Prompt(new UserMessage("hello"))).blockFirst(Duration.ofSeconds(5));
    assertEquals("I can help with your account.", chunk.getResult().getOutput().getText());
  }

  private static Prompt historyThen(UserMessage latest) {
    String toolText = "{\"amount\":2500.00,\"reference\":\"BILL-C1002-DUP\"}";
    return new Prompt(List.of(
        new UserMessage("what are my last transactions?"),
        new AssistantMessage(
            "",
            Map.of(),
            List.of(new AssistantMessage.ToolCall(
                "call-list-transactions", "function", "list_transactions", "{}"))),
        new ToolResponseMessage(List.of(
            new ToolResponseMessage.ToolResponse("call-list-transactions", "list_transactions", toolText))),
        new AssistantMessage(toolText),
        latest));
  }
}
