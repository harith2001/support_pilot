package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.supportpilot.agent.tool.BlockSimQuery;
import com.supportpilot.agent.tool.RaiseDisputeQuery;
import com.supportpilot.agent.tool.SupportTools;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MvcResult;

class RiskTierTest extends AbstractAgentPostgresTest {

  @Autowired
  private JdbcClient jdbc;

  @Autowired
  private SupportTools supportTools;

  @Test
  void readToolsRunInsideTheTurnWithoutAnAuditRow() throws Exception {
    UUID quote = chat("price quote");
    RecordedRequest fees = takeCoreRequest();
    assertEquals("POST", fees.getMethod());
    assertEquals("/api/v1/fees/quote", pathOnly(fees));
    assertEquals(0, audits(quote));

    UUID ticket = chat("ticket status");
    RecordedRequest status = takeCoreRequest();
    assertEquals("GET", status.getMethod());
    assertTrue(pathOnly(status).startsWith("/api/v1/tickets/"));
    assertEquals(0, audits(ticket));
  }

  @Test
  void createTicketRunsInsideTheTurnAndWritesOneAuditRow() throws Exception {
    UUID conversationId = chat("create a ticket");
    RecordedRequest request = takeCoreRequest();
    assertEquals("POST", request.getMethod());
    assertEquals("/api/v1/tickets", pathOnly(request));
    assertEquals(1, audits(conversationId));
    assertNull(CORE.takeRequest(200, TimeUnit.MILLISECONDS));
  }

  @Test
  void highWriteStoresAPendingApprovalAndDoesNotCallCore() throws Exception {
    String block = chatBody("block sim");
    assertTrue(block.contains("event:approval_required"));
    assertTrue(block.indexOf("event:approval_required") < block.indexOf("event:done"));
    assertFalse(block.contains("event:token"));
    assertTrue(block.contains("\"tool\":\"block_sim\""));
    assertTrue(block.contains("Block the SIM because the phone was lost."));
    assertNull(CORE.takeRequest(300, TimeUnit.MILLISECONDS));

    String dispute = chatBody("dispute charge");
    assertTrue(dispute.contains("event:approval_required"));
    assertTrue(dispute.contains("\"tool\":\"raise_dispute\""));
    assertTrue(dispute.contains(
        "Raise a dispute for transaction aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa because duplicate charge."));
    assertNull(CORE.takeRequest(300, TimeUnit.MILLISECONDS));
    Integer pending = jdbc.sql("SELECT COUNT(*) FROM agent.approvals WHERE status = 'PENDING' AND tool_name IN ('block_sim', 'raise_dispute')")
        .query((rs, row) -> rs.getInt(1))
        .single();
    assertTrue(pending >= 2);
  }

  @Test
  void highWriteCallbacksDoNotCallCore() throws Exception {
    assertThrows(IllegalStateException.class, () -> supportTools.blockSim(new BlockSimQuery("lost")));
    assertThrows(IllegalStateException.class, () -> supportTools.raiseDispute(
        new RaiseDisputeQuery("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "duplicate charge")));
    assertNull(CORE.takeRequest(200, TimeUnit.MILLISECONDS));
  }

  private int audits(UUID conversationId) {
    return jdbc.sql("SELECT COUNT(*) FROM agent.audit_log WHERE conversation_id = :id")
        .param("id", conversationId)
        .query((rs, row) -> rs.getInt(1))
        .single();
  }

  private UUID chat(String message) throws Exception {
    MvcResult result = dispatch(message);
    return UUID.fromString(result.getResponse().getHeader("X-Conversation-Id"));
  }

  private String chatBody(String message) throws Exception {
    return dispatch(message).getResponse().getContentAsString();
  }

  private MvcResult dispatch(String message) throws Exception {
    String token = login("C-1002");
    MvcResult async = mockMvc.perform(post("/api/chat")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":\"" + message + "\"}"))
        .andExpect(request().asyncStarted())
        .andReturn();
    return mockMvc.perform(asyncDispatch(async)).andExpect(status().isOk()).andReturn();
  }
}
