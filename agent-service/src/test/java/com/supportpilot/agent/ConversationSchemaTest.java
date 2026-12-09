package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class ConversationSchemaTest extends AbstractAgentPostgresTest {

  @Autowired
  private JdbcClient jdbc;

  @Test
  void agentTablesMatchSection73() {
    assertEquals(List.of("conversations", "messages"), names("""
        SELECT table_name
        FROM information_schema.tables
        WHERE table_schema = 'agent' AND table_type = 'BASE TABLE'
        ORDER BY table_name
        """));
    assertEquals(
        List.of(
            "id|uuid|null|NO",
            "customer_id|character varying|16|NO",
            "created_at|timestamp with time zone|null|NO"),
        columns("conversations"));
    assertEquals(
        List.of(
            "id|bigint|null|NO",
            "conversation_id|uuid|null|NO",
            "role|character varying|12|NO",
            "content|text|null|YES",
            "tool_calls_json|jsonb|null|YES",
            "tool_call_id|character varying|64|YES",
            "created_at|timestamp with time zone|null|NO"),
        columns("messages"));
    String idDefault = jdbc.sql("""
            SELECT column_default
            FROM information_schema.columns
            WHERE table_schema = 'agent' AND table_name = 'messages' AND column_name = 'id'
            """)
        .query((rs, row) -> rs.getString(1))
        .single();
    assertTrue(idDefault.contains("nextval"));
    assertEquals(List.of(), names("""
        SELECT table_name
        FROM information_schema.tables
        WHERE table_schema = 'agent'
          AND table_name IN ('approvals', 'trace_steps', 'audit_log')
        """));
    assertEquals(List.of("rag"), names("""
        SELECT schema_name
        FROM information_schema.schemata
        WHERE schema_name IN ('rag', 'core')
        ORDER BY schema_name
        """));
  }

  private List<String> columns(String table) {
    return jdbc.sql("""
            SELECT column_name, data_type, character_maximum_length, is_nullable
            FROM information_schema.columns
            WHERE table_schema = 'agent' AND table_name = :table
            ORDER BY ordinal_position
            """)
        .param("table", table)
        .query((rs, row) -> rs.getString("column_name")
            + "|"
            + rs.getString("data_type")
            + "|"
            + rs.getString("character_maximum_length")
            + "|"
            + rs.getString("is_nullable"))
        .list();
  }

  private List<String> names(String sql) {
    return jdbc.sql(sql).query((rs, row) -> rs.getString(1)).list();
  }
}
