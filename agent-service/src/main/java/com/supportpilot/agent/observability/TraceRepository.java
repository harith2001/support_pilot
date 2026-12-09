package com.supportpilot.agent.observability;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class TraceRepository {

  static final String LIST_ORDER = "ORDER BY created_at, step_index, id";

  private final JdbcClient jdbc;

  public TraceRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public void insert(
      UUID traceId,
      UUID conversationId,
      int stepIndex,
      String stepType,
      String name,
      String inputSummary,
      String outputSummary,
      Integer latencyMs,
      Integer promptTokens,
      Integer completionTokens,
      BigDecimal costUsd,
      String status) {
    jdbc.sql("""
            INSERT INTO agent.trace_steps (
              trace_id, conversation_id, step_index, step_type, name,
              input_summary, output_summary, latency_ms,
              prompt_tokens, completion_tokens, cost_usd, status)
            VALUES (
              :traceId, :conversationId, :stepIndex, :stepType, :name,
              :inputSummary, :outputSummary, :latencyMs,
              :promptTokens, :completionTokens, :costUsd, :status)
            """)
        .param("traceId", traceId)
        .param("conversationId", conversationId)
        .param("stepIndex", stepIndex)
        .param("stepType", stepType)
        .param("name", name)
        .param("inputSummary", inputSummary)
        .param("outputSummary", outputSummary)
        .param("latencyMs", latencyMs)
        .param("promptTokens", promptTokens)
        .param("completionTokens", completionTokens)
        .param("costUsd", costUsd)
        .param("status", status)
        .update();
  }

  public List<TraceStep> list(UUID conversationId) {
    return jdbc.sql("""
            SELECT id, trace_id, conversation_id, step_index, step_type, name,
                   input_summary, output_summary, latency_ms,
                   prompt_tokens, completion_tokens, cost_usd, status, created_at
            FROM agent.trace_steps
            WHERE conversation_id = :conversationId
            """ + LIST_ORDER)
        .param("conversationId", conversationId)
        .query(this::map)
        .list();
  }

  private TraceStep map(ResultSet rs, int row) throws SQLException {
    return new TraceStep(
        rs.getLong("id"),
        rs.getObject("trace_id", UUID.class),
        rs.getObject("conversation_id", UUID.class),
        rs.getInt("step_index"),
        rs.getString("step_type"),
        rs.getString("name"),
        rs.getString("input_summary"),
        rs.getString("output_summary"),
        (Integer) rs.getObject("latency_ms"),
        (Integer) rs.getObject("prompt_tokens"),
        (Integer) rs.getObject("completion_tokens"),
        rs.getBigDecimal("cost_usd"),
        rs.getString("status"),
        rs.getObject("created_at", OffsetDateTime.class).toInstant());
  }
}
