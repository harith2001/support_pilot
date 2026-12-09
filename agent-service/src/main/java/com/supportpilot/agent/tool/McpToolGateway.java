package com.supportpilot.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.ai.tool.ToolCallback;

public class McpToolGateway {

  private final Map<String, ToolCallback> pinned;
  private final ObjectMapper objectMapper;

  public McpToolGateway(List<ToolCallback> pinned, ObjectMapper objectMapper) {
    Map<String, ToolCallback> callbacks = new LinkedHashMap<>();
    for (ToolCallback callback : pinned) {
      callbacks.put(callback.getToolDefinition().name(), callback);
    }
    this.pinned = Map.copyOf(callbacks);
    this.objectMapper = objectMapper;
  }

  public List<ToolCallback> pinned() {
    return List.copyOf(pinned.values());
  }

  public String call(String name, String json) {
    ToolCallback callback = pinned.get(name);
    if (callback == null) {
      throw new IllegalStateException("The tool is missing.");
    }
    return text(callback.call(json));
  }

  private String text(String raw) {
    if (raw == null || raw.isBlank()) {
      return raw == null ? "" : raw;
    }
    try {
      JsonNode node = objectMapper.readTree(raw);
      if (node.isArray() && !node.isEmpty() && node.get(0).isObject() && node.get(0).has("text")) {
        StringBuilder out = new StringBuilder();
        for (JsonNode item : node) {
          JsonNode text = item.get("text");
          if (text != null && text.isTextual()) {
            out.append(text.asText());
          }
        }
        return out.toString();
      }
      if (node.isObject() && node.has("text") && node.get("text").isTextual() && node.has("type")) {
        return node.get("text").asText();
      }
    } catch (Exception ex) {
      return raw;
    }
    return raw;
  }
}
