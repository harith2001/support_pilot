package com.supportpilot.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.supportpilot.mcp.core.CoreRestClient;
import com.supportpilot.mcp.config.McpProperties;
import com.supportpilot.mcp.identity.CustomerResolver;
import com.supportpilot.mcp.tool.AccountMcpTools;
import com.supportpilot.mcp.tool.ToolResultShaper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.mock.env.MockEnvironment;

class McpToolSchemaSnapshotTest {

  @Test
  void schemasMatchTheSnapshotAndOmitKnowledgeSearch() throws Exception {
    MockEnvironment environment = new MockEnvironment();
    environment.setActiveProfiles("test");
    AccountMcpTools tools = new AccountMcpTools(
        new CoreRestClient(new McpProperties("token", "http://127.0.0.1:9", "key")),
        new CustomerResolver(environment),
        new ToolResultShaper(new ObjectMapper()),
        new ObjectMapper());
    ToolCallback[] callbacks = MethodToolCallbackProvider.builder().toolObjects(tools).build().getToolCallbacks();
    ObjectMapper mapper = new ObjectMapper();
    ObjectNode actual = mapper.createObjectNode();
    TreeMap<String, JsonNode> ordered = new TreeMap<>();
    for (ToolCallback callback : callbacks) {
      String name = callback.getToolDefinition().name();
      assertFalse("search_knowledge_base".equals(name));
      ordered.put(name, mapper.readTree(callback.getToolDefinition().inputSchema()));
    }
    ordered.forEach(actual::set);
    assertEquals(
        java.util.List.of(
            "block_sim",
            "create_ticket",
            "get_account_summary",
            "get_fee_quote",
            "get_ticket_status",
            "list_transactions",
            "raise_dispute"),
        java.util.List.copyOf(ordered.keySet()));
    Path snapshot = Path.of("src", "test", "resources", "mcp-tool-schemas.snapshot.json");
    if (!Files.exists(snapshot)) {
      Files.createDirectories(snapshot.getParent());
      Files.writeString(snapshot, mapper.writerWithDefaultPrettyPrinter().writeValueAsString(actual));
    }
    JsonNode expected = mapper.readTree(Files.readString(snapshot));
    assertEquals(expected, actual);
  }
}
