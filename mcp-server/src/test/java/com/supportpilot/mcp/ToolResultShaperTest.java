package com.supportpilot.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.supportpilot.mcp.tool.ToolResultShaper;
import org.junit.jupiter.api.Test;

class ToolResultShaperTest {

  private final ObjectMapper objectMapper = new ObjectMapper();
  private final ToolResultShaper shaper = new ToolResultShaper(objectMapper);

  @Test
  void defaultSliceIsTenAndLimitAboveFiftyBecomesFifty() throws Exception {
    String ten = shaper.transactions(rows(12, false), null);
    assertEquals(10, objectMapper.readTree(ten).get("transactions").size());
    String fifty = shaper.transactions(rows(60, false), 80);
    assertEquals(50, objectMapper.readTree(fifty).get("transactions").size());
  }

  @Test
  void longMemoBecomesOneHundredTwentyCharactersWithoutMemo() throws Exception {
    ObjectNode row = objectMapper.createObjectNode();
    row.put("id", "33333333-3333-3333-3333-333333330001");
    row.put("memo", "a".repeat(150));
    ArrayNode array = objectMapper.createArrayNode().add(row);
    String result = shaper.transactions(objectMapper.writeValueAsString(array), 10);
    assertFalse(result.contains("\"memo\""));
    String text = objectMapper.readTree(result).get("transactions").get(0).get("untrustedText").asText();
    assertEquals(120, text.length());
    assertEquals("a".repeat(120), text);
    assertFalse(result.contains("..."));
  }

  @Test
  void blankMemoOmitsUntrustedText() throws Exception {
    ObjectNode row = objectMapper.createObjectNode();
    row.put("id", "1");
    row.put("memo", "  ");
    String result = shaper.transactions(objectMapper.writeValueAsString(objectMapper.createArrayNode().add(row)), 10);
    assertFalse(result.contains("untrustedText"));
    assertFalse(result.contains("\"memo\""));
  }

  @Test
  void memoLessArrayWithinTheLimitIsUnchanged() {
    String body = "[{\"type\":\"BILL_PAY\",\"amount\":2500.00,\"reference\":\"BILL-C1002-DUP\"}]";
    assertEquals(body, shaper.transactions(body, null));
    assertTrue(shaper.transactions(body, 10).contains("2500.00"));
  }

  private String rows(int count, boolean memo) throws Exception {
    ArrayNode array = objectMapper.createArrayNode();
    for (int index = 0; index < count; index++) {
      ObjectNode row = array.addObject();
      row.put("id", "row-" + index);
      if (memo) {
        row.put("memo", "note");
      }
    }
    return objectMapper.writeValueAsString(array);
  }
}
