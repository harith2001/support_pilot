package com.supportpilot.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;

class ConversationSchemaTest extends AbstractAgentPostgresTest {

  @Autowired
  private JdbcClient jdbc;

  @Test
  void agentTablesMatchSection73() throws Exception {
    assertEquals(List.of("approvals", "audit_log", "conversations", "messages", "trace_steps"), names("""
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
    assertEquals(
        List.of(
            "id|bigint|null|NO",
            "trace_id|uuid|null|NO",
            "conversation_id|uuid|null|NO",
            "step_index|integer|null|NO",
            "step_type|character varying|16|NO",
            "name|character varying|80|NO",
            "input_summary|text|null|YES",
            "output_summary|text|null|YES",
            "latency_ms|integer|null|YES",
            "prompt_tokens|integer|null|YES",
            "completion_tokens|integer|null|YES",
            "cost_usd|numeric|null|YES",
            "status|character varying|12|NO",
            "created_at|timestamp with time zone|null|NO"),
        columns("trace_steps"));
    assertEquals(List.of(10, 6), jdbc.sql("""
            SELECT numeric_precision, numeric_scale
            FROM information_schema.columns
            WHERE table_schema = 'agent' AND table_name = 'trace_steps' AND column_name = 'cost_usd'
            """)
        .query((rs, row) -> List.of(rs.getInt(1), rs.getInt(2)))
        .single());
    String traceIdDefault = jdbc.sql("""
            SELECT column_default
            FROM information_schema.columns
            WHERE table_schema = 'agent' AND table_name = 'trace_steps' AND column_name = 'id'
            """)
        .query((rs, row) -> rs.getString(1))
        .single();
    assertTrue(traceIdDefault.contains("nextval"));
    String createdDefault = jdbc.sql("""
            SELECT column_default
            FROM information_schema.columns
            WHERE table_schema = 'agent' AND table_name = 'trace_steps' AND column_name = 'created_at'
            """)
        .query((rs, row) -> rs.getString(1))
        .single();
    assertTrue(createdDefault.toLowerCase(Locale.ROOT).contains("now"));
    String changelog = new ClassPathResource("db/changelog/004-agent-trace.yaml")
        .getContentAsString(StandardCharsets.UTF_8);
    assertFalse(changelog.toLowerCase(Locale.ROOT).contains("insert"));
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
