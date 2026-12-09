package com.supportpilot.agent.approval;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;

public final class CanonicalJson {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private CanonicalJson() {}

  public static String json(JsonNode node) {
    StringBuilder out = new StringBuilder();
    write(node, out);
    return out.toString();
  }

  public static String hash(JsonNode node) {
    return sha256(json(node));
  }

  public static String sha256(String value) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 is missing.", ex);
    }
  }

  private static void write(JsonNode node, StringBuilder out) {
    if (node == null || node.isNull() || node.isMissingNode()) {
      out.append("null");
      return;
    }
    if (node.isObject()) {
      List<String> names = new ArrayList<>();
      node.fieldNames().forEachRemaining(names::add);
      names.sort(Comparator.naturalOrder());
      out.append('{');
      boolean first = true;
      for (String name : names) {
        JsonNode child = node.get(name);
        if (child == null || child.isNull() || child.isMissingNode()) {
          continue;
        }
        if (!first) {
          out.append(',');
        }
        first = false;
        out.append(quote(name));
        out.append(':');
        write(child, out);
      }
      out.append('}');
      return;
    }
    if (node.isArray()) {
      out.append('[');
      for (int index = 0; index < node.size(); index++) {
        if (index > 0) {
          out.append(',');
        }
        write(node.get(index), out);
      }
      out.append(']');
      return;
    }
    if (node.isTextual()) {
      out.append(quote(node.asText()));
      return;
    }
    if (node.isIntegralNumber()) {
      out.append(node.bigIntegerValue().toString());
      return;
    }
    if (node.isFloatingPointNumber()) {
      out.append(node.decimalValue().stripTrailingZeros().toPlainString());
      return;
    }
    if (node.isBoolean()) {
      out.append(node.booleanValue() ? "true" : "false");
      return;
    }
    out.append(node.asText());
  }

  private static String quote(String value) {
    try {
      return MAPPER.writeValueAsString(value);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("The JSON value is invalid.", ex);
    }
  }
}
