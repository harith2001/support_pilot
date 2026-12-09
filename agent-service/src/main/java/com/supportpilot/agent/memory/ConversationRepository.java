package com.supportpilot.agent.memory;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ConversationRepository {

  public record ConversationRow(UUID id, String customerId, Instant createdAt) {}

  private final JdbcClient jdbc;

  public ConversationRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public ConversationRow insert(String customerId) {
    UUID id = UUID.randomUUID();
    jdbc.sql("""
            INSERT INTO agent.conversations (id, customer_id)
            VALUES (:id, :customerId)
            """)
        .param("id", id)
        .param("customerId", customerId)
        .update();
    return find(id).orElseThrow();
  }

  public Optional<ConversationRow> find(UUID id) {
    return jdbc.sql("""
            SELECT id, customer_id, created_at
            FROM agent.conversations
            WHERE id = :id
            """)
        .param("id", id)
        .query(this::map)
        .optional();
  }

  private ConversationRow map(ResultSet rs, int row) throws SQLException {
    return new ConversationRow(
        rs.getObject("id", UUID.class),
        rs.getString("customer_id"),
        rs.getObject("created_at", OffsetDateTime.class).toInstant());
  }
}
