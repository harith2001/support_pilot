package com.supportpilot.agent.audit;

import java.sql.Types;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

@Repository
public class AuditRepository {

  private final JdbcClient jdbc;

  public AuditRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public void insert(
      UUID conversationId,
      String customerId,
      String action,
      String argsJson,
      UUID approvalId,
      String result) {
    StatementSpec spec = jdbc.sql("""
            INSERT INTO agent.audit_log
              (conversation_id, customer_id, action, args_json, approval_id, result)
            VALUES
              (:conversationId, :customerId, :action, CAST(:argsJson AS jsonb), :approvalId, :result)
            """)
        .param("conversationId", conversationId)
        .param("customerId", customerId)
        .param("action", action)
        .param("argsJson", argsJson)
        .param("result", result);
    if (approvalId == null) {
      spec.param("approvalId", null, Types.OTHER);
    } else {
      spec.param("approvalId", approvalId);
    }
    spec.update();
  }
}
