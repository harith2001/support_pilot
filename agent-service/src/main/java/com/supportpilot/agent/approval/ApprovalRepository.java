package com.supportpilot.agent.approval;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ApprovalRepository {

  private final JdbcClient jdbc;

  public ApprovalRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public void insert(ApprovalRow row) {
    jdbc.sql("""
            INSERT INTO agent.approvals (
              id, conversation_id, customer_id, tool_name, tool_call_id,
              args_json, args_hash, summary, status, expires_at, created_at)
            VALUES (
              :id, :conversationId, :customerId, :toolName, :toolCallId,
              CAST(:argsJson AS jsonb), :argsHash, :summary, 'PENDING', :expiresAt, :createdAt)
            """)
        .param("id", row.id())
        .param("conversationId", row.conversationId())
        .param("customerId", row.customerId())
        .param("toolName", row.toolName())
        .param("toolCallId", row.toolCallId())
        .param("argsJson", row.argsJson())
        .param("argsHash", row.argsHash())
        .param("summary", row.summary())
        .param("expiresAt", offset(row.expiresAt()))
        .param("createdAt", offset(row.createdAt()))
        .update();
  }

  public Optional<ApprovalRow> find(UUID id) {
    return jdbc.sql("""
            SELECT id, conversation_id, customer_id, tool_name, tool_call_id,
                   args_json::text AS args_json, args_hash, summary, status,
                   expires_at, decided_at, created_at
            FROM agent.approvals
            WHERE id = :id
            """)
        .param("id", id)
        .query(this::map)
        .optional();
  }

  public int claim(UUID id, String customerId, Instant decidedAt) {
    return jdbc.sql("""
            UPDATE agent.approvals
            SET status = 'APPROVED', decided_at = :decidedAt
            WHERE id = :id
              AND customer_id = :customerId
              AND status = 'PENDING'
              AND expires_at > now()
            """)
        .param("id", id)
        .param("customerId", customerId)
        .param("decidedAt", offset(decidedAt))
        .update();
  }

  public int reject(UUID id, String customerId, Instant decidedAt) {
    return jdbc.sql("""
            UPDATE agent.approvals
            SET status = 'REJECTED', decided_at = :decidedAt
            WHERE id = :id
              AND customer_id = :customerId
              AND status = 'PENDING'
              AND expires_at > now()
            """)
        .param("id", id)
        .param("customerId", customerId)
        .param("decidedAt", offset(decidedAt))
        .update();
  }

  public int markExpired(UUID id, Instant decidedAt) {
    return jdbc.sql("""
            UPDATE agent.approvals
            SET status = 'EXPIRED', decided_at = :decidedAt
            WHERE id = :id AND status = 'PENDING'
            """)
        .param("id", id)
        .param("decidedAt", offset(decidedAt))
        .update();
  }

  public int markExecuted(UUID id) {
    return jdbc.sql("""
            UPDATE agent.approvals
            SET status = 'EXECUTED'
            WHERE id = :id AND status = 'APPROVED'
            """)
        .param("id", id)
        .update();
  }

  private ApprovalRow map(ResultSet rs, int row) throws SQLException {
    String hash = rs.getString("args_hash");
    return new ApprovalRow(
        rs.getObject("id", UUID.class),
        rs.getObject("conversation_id", UUID.class),
        rs.getString("customer_id"),
        rs.getString("tool_name"),
        rs.getString("tool_call_id"),
        rs.getString("args_json"),
        hash == null ? null : hash.trim(),
        rs.getString("summary"),
        rs.getString("status"),
        instant(rs, "expires_at"),
        instant(rs, "decided_at"),
        instant(rs, "created_at"));
  }

  private static Instant instant(ResultSet rs, String column) throws SQLException {
    OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
    return value == null ? null : value.toInstant();
  }

  private static OffsetDateTime offset(Instant instant) {
    return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
  }
}
