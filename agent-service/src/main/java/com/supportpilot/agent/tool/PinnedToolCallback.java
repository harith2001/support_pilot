package com.supportpilot.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.supportpilot.agent.memory.TurnContext;
import java.util.UUID;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.lang.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public class PinnedToolCallback implements ToolCallback {

  private final ToolCallback delegate;
  private final String name;
  private final ObjectMapper objectMapper;

  public PinnedToolCallback(ToolCallback delegate, String name, ObjectMapper objectMapper) {
    this.delegate = delegate;
    this.name = name;
    this.objectMapper = objectMapper;
  }

  @Override
  public ToolDefinition getToolDefinition() {
    ToolDefinition raw = delegate.getToolDefinition();
    return DefaultToolDefinition.builder()
        .name(name)
        .description(raw.description())
        .inputSchema(stripSchema(raw.inputSchema()))
        .build();
  }

  @Override
  public ToolMetadata getToolMetadata() {
    return delegate.getToolMetadata();
  }

  @Override
  public String call(String toolInput) {
    return call(toolInput, null);
  }

  @Override
  public String call(String toolInput, @Nullable ToolContext toolContext) {
    ObjectNode node = objectArgs(toolInput);
    node.remove("customerId");
    node.remove("idempotencyKey");
    String override = IdempotencyOverride.get();
    if (highRisk() && (override == null || override.isBlank())) {
      throw new IllegalStateException("A callback must not call this tool.");
    }
    node.put("customerId", identity());
    if ("create_ticket".equals(name)) {
      node.put("idempotencyKey", UUID.randomUUID().toString());
    } else if (highRisk()) {
      node.put("idempotencyKey", override);
    }
    String json = node.toString();
    if (toolContext == null) {
      return delegate.call(json);
    }
    return delegate.call(json, toolContext);
  }

  private boolean highRisk() {
    return "block_sim".equals(name) || "raise_dispute".equals(name);
  }

  private String identity() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication != null && authentication.isAuthenticated()) {
      String authName = authentication.getName();
      if (authName != null && !authName.isBlank() && !"anonymousUser".equals(authName)) {
        return authName;
      }
    }
    if (!TurnContext.isEmpty()) {
      return TurnContext.customerId();
    }
    throw new IllegalStateException("The customer is missing.");
  }

  private ObjectNode objectArgs(String toolInput) {
    if (toolInput == null || toolInput.isBlank()) {
      return objectMapper.createObjectNode();
    }
    try {
      JsonNode node = objectMapper.readTree(toolInput);
      if (node instanceof ObjectNode objectNode) {
        return objectNode.deepCopy();
      }
    } catch (Exception ex) {
      throw new IllegalStateException("The tool arguments are invalid.", ex);
    }
    return objectMapper.createObjectNode();
  }

  private String stripSchema(String schema) {
    try {
      JsonNode node = objectMapper.readTree(schema);
      if (!(node instanceof ObjectNode objectNode)) {
        return schema;
      }
      JsonNode properties = objectNode.get("properties");
      if (properties instanceof ObjectNode propertyNode) {
        propertyNode.remove("customerId");
        propertyNode.remove("idempotencyKey");
      }
      JsonNode required = objectNode.get("required");
      if (required instanceof ArrayNode requiredNode) {
        ArrayNode kept = objectMapper.createArrayNode();
        for (JsonNode item : requiredNode) {
          String field = item.asText();
          if (!"customerId".equals(field) && !"idempotencyKey".equals(field)) {
            kept.add(item);
          }
        }
        objectNode.set("required", kept);
      }
      return objectMapper.writeValueAsString(objectNode);
    } catch (Exception ex) {
      return schema;
    }
  }
}
