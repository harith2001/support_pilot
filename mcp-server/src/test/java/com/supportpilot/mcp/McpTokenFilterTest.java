package com.supportpilot.mcp;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
  "mcp.token=test-mcp-token",
  "core.api-key=test-core-key",
  "core.base-url=http://127.0.0.1:9"
})
class McpTokenFilterTest {

  private static final String WRONG = "supplied-token-not-in-the-body";

  @Autowired
  private MockMvc mockMvc;

  @Test
  void missingTokenReturns401() throws Exception {
    mockMvc.perform(get("/sse"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
        .andExpect(jsonPath("$.message").value("MCP token is missing or invalid."));
  }

  @Test
  void wrongTokenReturns401WithoutTheToken() throws Exception {
    MvcResult result = mockMvc.perform(get("/sse").header("Authorization", "Bearer " + WRONG))
        .andExpect(status().isUnauthorized())
        .andReturn();
    String body = result.getResponse().getContentAsString();
    assertFalse(body.contains(WRONG));
    assertTrue(body.contains("UNAUTHORIZED"));
  }

  @Test
  void correctBearerTokenIsAllowedThrough() throws Exception {
    int status = mockMvc.perform(get("/dev/inspector").header("Authorization", "Bearer test-mcp-token"))
        .andReturn()
        .getResponse()
        .getStatus();
    assertTrue(status != 401);
  }

  @Test
  void correctHeaderTokenIsAllowedThrough() throws Exception {
    int status = mockMvc.perform(get("/dev/inspector").header("X-MCP-Token", "test-mcp-token"))
        .andReturn()
        .getResponse()
        .getStatus();
    assertTrue(status != 401);
  }
}
