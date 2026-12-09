package com.supportpilot.agent.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.agent.guardrail.GuardrailService;
import java.util.ArrayList;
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

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private final AtomicReference<Prompt> lastPrompt = new AtomicReference<>();

  @Override
  public ChatResponse call(Prompt prompt) {
    lastPrompt.set(prompt);
    Message latest = latestMessage(prompt);
    if (latest instanceof ToolResponseMessage toolResponse) {
      return fromTool(toolResponse);
    }
    String userText = latest instanceof UserMessage userMessage && userMessage.getText() != null
        ? userMessage.getText()
        : "";
    String lower = userText.toLowerCase(Locale.ROOT);
    if (lower.contains("transaction")) {
      AssistantMessage message = new AssistantMessage(
          "",
          Map.of(),
          List.of(new AssistantMessage.ToolCall(
              "call-list-transactions", "function", "list_transactions", "{}")));
      return response(message);
    }
    if (lower.contains("policy") || lower.contains("fee")) {
      AssistantMessage message = new AssistantMessage(
          "",
          Map.of(),
          List.of(new AssistantMessage.ToolCall(
              "call-search-knowledge-base",
              "function",
              "search_knowledge_base",
              queryArguments(userText))));
      return response(message);
    }
    if (lower.contains("block sim")) {
      return toolCall("call-block-sim", "block_sim", "{\"reason\":\"the phone was lost\",\"customerId\":\"C-1001\"}");
    }
    if (lower.contains("dispute charge")) {
      return toolCall(
          "call-raise-dispute",
          "raise_dispute",
          "{\"transactionId\":\"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa\",\"reason\":\"duplicate charge\",\"customerId\":\"C-1001\",\"idempotencyKey\":\"model-key\"}");
    }
    if (lower.contains("price quote")) {
      return toolCall(
          "call-fee-quote",
          "get_fee_quote",
          "{\"type\":\"P2P\",\"amount\":25.5,\"destinationCountry\":\"IN\",\"customerId\":\"C-1001\"}");
    }
    if (lower.contains("ticket status")) {
      return toolCall("call-ticket-status", "get_ticket_status", "{\"ticketId\":\"T-1002\",\"customerId\":\"C-1001\"}");
    }
    if (lower.contains("create a ticket")) {
      return toolCall(
          "call-create-ticket",
          "create_ticket",
          "{\"category\":\"GENERAL\",\"summary\":\"The card failed\",\"priority\":\"HIGH\",\"customerId\":\"C-1001\",\"idempotencyKey\":\"model-key\"}");
    }
    if (lower.contains("seven tool calls")) {
      List<AssistantMessage.ToolCall> calls = new ArrayList<>();
      for (int index = 1; index <= 7; index++) {
        calls.add(new AssistantMessage.ToolCall(
            "call-account-" + index, "function", "get_account_summary", "{}"));
      }
      return response(new AssistantMessage("", Map.of(), calls));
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

  public Prompt lastPrompt() {
    return lastPrompt.get();
  }

  private static ChatResponse fromTool(ToolResponseMessage toolResponse) {
    for (ToolResponseMessage.ToolResponse tool : toolResponse.getResponses()) {
      if ("search_knowledge_base".equals(tool.name())) {
        return response(new AssistantMessage(knowledgeAnswer(GuardrailService.unwrap(tool.responseData()))));
      }
    }
    return response(new AssistantMessage(toolText(toolResponse)));
  }

  private static String knowledgeAnswer(String data) {
    String text = data == null ? "" : data;
    int start = text.indexOf('[');
    if (start < 0) {
      return "I don't know";
    }
    JsonNode node = readArray(text.substring(start));
    if (!node.isArray() || node.isEmpty()) {
      return "I don't know";
    }
    JsonNode docId = node.get(0).get("doc_id");
    if (docId == null || docId.asText().isBlank()) {
      return "I don't know";
    }
    return "The knowledge base returned a result. [kb:" + docId.asText() + "]";
  }

  private static JsonNode readArray(String json) {
    try {
      return MAPPER.readTree(json);
    } catch (Exception ignored) {
      try {
        String decoded = MAPPER.readTree("\"" + json + "\"").asText();
        return MAPPER.readTree(decoded);
      } catch (Exception ex) {
        throw new IllegalStateException("The knowledge result is invalid.", ex);
      }
    }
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
    for (ToolResponseMessage.ToolResponse response : toolResponse.getResponses()) {
      if (response.responseData() != null) {
        text.append(GuardrailService.unwrap(response.responseData()));
      }
    }
    return text.toString();
  }

  private static ChatResponse toolCall(String id, String name, String arguments) {
    return response(new AssistantMessage(
        "", Map.of(), List.of(new AssistantMessage.ToolCall(id, "function", name, arguments))));
  }
}
