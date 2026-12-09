package com.supportpilot.mcp.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

@Component
public class ToolResultShaper {

  private static final int DEFAULT_LIMIT = 10;
  private static final int MAX_LIMIT = 50;
  private static final int MEMO_LIMIT = 120;

  private final ObjectMapper objectMapper;

  public ToolResultShaper(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public int cap(Integer limit) {
    if (limit == null) {
      return DEFAULT_LIMIT;
    }
    if (limit > MAX_LIMIT) {
      return MAX_LIMIT;
    }
    if (limit < 1) {
      return DEFAULT_LIMIT;
    }
    return limit;
  }

  public String transactions(String body, Integer limit) {
    int capped = cap(limit);
    if (body == null) {
      return "";
    }
    JsonNode root;
    try {
      root = objectMapper.readTree(body);
    } catch (Exception ex) {
      return body;
    }
    if (!root.isArray()) {
      return body;
    }
    boolean anyMemo = false;
    for (JsonNode row : root) {
      if (row.has("memo")) {
        anyMemo = true;
        break;
      }
    }
    if (!anyMemo && root.size() <= capped) {
      return body;
    }
    ArrayNode rows = objectMapper.createArrayNode();
    int count = Math.min(root.size(), capped);
    for (int index = 0; index < count; index++) {
      rows.add(shapeRow(root.get(index)));
    }
    ObjectNode out = objectMapper.createObjectNode();
    out.set("transactions", rows);
    try {
      return objectMapper.writeValueAsString(out);
    } catch (Exception ex) {
      throw new IllegalStateException("The transaction result is invalid.", ex);
    }
  }

  private JsonNode shapeRow(JsonNode row) {
    if (!row.isObject()) {
      return row;
    }
    ObjectNode copy = ((ObjectNode) row).deepCopy();
    JsonNode memo = copy.remove("memo");
    if (memo != null && memo.isTextual() && !memo.asText().isBlank()) {
      String text = memo.asText();
      if (text.length() > MEMO_LIMIT) {
        text = text.substring(0, MEMO_LIMIT);
      }
      copy.put("untrustedText", text);
    }
    return copy;
  }
}
