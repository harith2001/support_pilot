package com.supportpilot.agent.memory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Component;

@Component
public class MemoryWindow {

  private final ObjectMapper objectMapper;

  public MemoryWindow(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public List<Message> toPriorMessages(List<StoredMessage> rows) {
    List<Message> messages = new ArrayList<>();
    for (StoredMessage row : rows) {
      messages.add(toMessage(row, rows));
    }
    return messages;
  }

  private Message toMessage(StoredMessage row, List<StoredMessage> rows) {
    return switch (row.role()) {
      case "USER" -> new UserMessage(text(row.content()));
      case "TOOL" -> toolMessage(row, rows);
      default -> assistantMessage(row);
    };
  }

  private AssistantMessage assistantMessage(StoredMessage row) {
    List<AssistantMessage.ToolCall> toolCalls = toolCalls(row.toolCallsJson());
    if (!toolCalls.isEmpty()) {
      return new AssistantMessage(text(row.content()), Map.of(), toolCalls);
    }
    return new AssistantMessage(text(row.content()));
  }

  private ToolResponseMessage toolMessage(StoredMessage row, List<StoredMessage> rows) {
    String name = toolName(row.toolCallId(), rows);
    return new ToolResponseMessage(List.of(
        new ToolResponseMessage.ToolResponse(row.toolCallId(), name, text(row.content()))));
  }

  private String toolName(String toolCallId, List<StoredMessage> rows) {
    if (toolCallId == null) {
      return "tool";
    }
    for (StoredMessage row : rows) {
      for (AssistantMessage.ToolCall call : toolCalls(row.toolCallsJson())) {
        if (toolCallId.equals(call.id())) {
          return call.name();
        }
      }
    }
    return "tool";
  }

  private List<AssistantMessage.ToolCall> toolCalls(String json) {
    if (json == null || json.isBlank()) {
      return List.of();
    }
    try {
      JsonNode root = objectMapper.readTree(json);
      if (!root.isArray()) {
        return List.of();
      }
      List<AssistantMessage.ToolCall> calls = new ArrayList<>();
      for (JsonNode node : root) {
        calls.add(new AssistantMessage.ToolCall(
            node.path("id").asText(""),
            node.path("type").asText("function"),
            node.path("name").asText(""),
            node.path("arguments").asText("{}")));
      }
      return calls;
    } catch (Exception ex) {
      return List.of();
    }
  }

  private static String text(String value) {
    return value == null ? "" : value;
  }
}
