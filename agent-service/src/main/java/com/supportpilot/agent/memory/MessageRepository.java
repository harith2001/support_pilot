package com.supportpilot.agent.memory;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class MessageRepository {

  private final JdbcClient jdbc;

  public MessageRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public void insertUser(UUID conversationId, String content) {
    jdbc.sql("""
            INSERT INTO agent.messages (conversation_id, role, content)
            VALUES (:conversationId, 'USER', :content)
            """)
        .param("conversationId", conversationId)
        .param("content", content)
        .update();
  }

  public void insertAssistantToolCall(UUID conversationId, String content, String toolCallsJson) {
    jdbc.sql("""
            INSERT INTO agent.messages (conversation_id, role, content, tool_calls_json)
            VALUES (:conversationId, 'ASSISTANT', :content, CAST(:toolCallsJson AS jsonb))
            """)
        .param("conversationId", conversationId)
        .param("content", content)
        .param("toolCallsJson", toolCallsJson)
        .update();
  }

  public void insertTool(UUID conversationId, String content, String toolCallId) {
    jdbc.sql("""
            INSERT INTO agent.messages (conversation_id, role, content, tool_call_id)
            VALUES (:conversationId, 'TOOL', :content, :toolCallId)
            """)
        .param("conversationId", conversationId)
        .param("content", content)
        .param("toolCallId", toolCallId)
        .update();
  }

  public void insertAssistant(UUID conversationId, String content) {
    jdbc.sql("""
            INSERT INTO agent.messages (conversation_id, role, content)
            VALUES (:conversationId, 'ASSISTANT', :content)
            """)
        .param("conversationId", conversationId)
        .param("content", content)
        .update();
  }

  public List<StoredMessage> last(UUID conversationId) {
    List<StoredMessage> rows = query(conversationId, "ORDER BY id DESC LIMIT 20");
    List<StoredMessage> chronological = new ArrayList<>(rows);
    Collections.reverse(chronological);
    return chronological;
  }

  public List<StoredMessage> history(UUID conversationId) {
    return query(conversationId, "ORDER BY id ASC");
  }

  private List<StoredMessage> query(UUID conversationId, String order) {
    return jdbc.sql("""
            SELECT id, conversation_id, role, content, tool_calls_json::text AS tool_calls_json,
                   tool_call_id, created_at
            FROM agent.messages
            WHERE conversation_id = :conversationId
            """ + order)
        .param("conversationId", conversationId)
        .query(this::map)
        .list();
  }

  private StoredMessage map(ResultSet rs, int row) throws SQLException {
    return new StoredMessage(
        rs.getLong("id"),
        rs.getObject("conversation_id", UUID.class),
        rs.getString("role"),
        rs.getString("content"),
        rs.getString("tool_calls_json"),
        rs.getString("tool_call_id"),
        rs.getObject("created_at", OffsetDateTime.class).toInstant());
  }
}
