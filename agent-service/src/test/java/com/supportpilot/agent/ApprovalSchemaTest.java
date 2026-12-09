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

class ApprovalSchemaTest extends AbstractAgentPostgresTest {

  @Autowired
  private JdbcClient jdbc;

  @Test
  void approvalTablesMatchSection73AndInsertNoRows() throws Exception {
    assertEquals(
        List.of(
            "id|uuid|null|NO",
            "conversation_id|uuid|null|NO",
            "customer_id|character varying|16|NO",
            "tool_name|character varying|64|NO",
            "tool_call_id|character varying|64|NO",
            "args_json|jsonb|null|NO",
            "args_hash|character|64|NO",
            "summary|text|null|NO",
            "status|character varying|12|NO",
            "expires_at|timestamp with time zone|null|NO",
            "decided_at|timestamp with time zone|null|YES",
            "created_at|timestamp with time zone|null|NO"),
        columns("approvals"));
    assertEquals(
        List.of(
            "id|bigint|null|NO",
            "conversation_id|uuid|null|NO",
            "customer_id|character varying|16|NO",
            "action|character varying|64|NO",
            "args_json|jsonb|null|NO",
            "approval_id|uuid|null|YES",
            "result|character varying|16|NO",
            "created_at|timestamp with time zone|null|NO"),
        columns("audit_log"));
    String statusDefault = jdbc.sql("""
            SELECT column_default
            FROM information_schema.columns
            WHERE table_schema = 'agent' AND table_name = 'approvals' AND column_name = 'status'
            """)
        .query((rs, row) -> rs.getString(1))
        .single();
    assertTrue(statusDefault.contains("PENDING"));
    String idDefault = jdbc.sql("""
            SELECT column_default
            FROM information_schema.columns
            WHERE table_schema = 'agent' AND table_name = 'audit_log' AND column_name = 'id'
            """)
        .query((rs, row) -> rs.getString(1))
        .single();
    assertTrue(idDefault.contains("nextval"));
    String changelog = new ClassPathResource("db/changelog/003-agent-approvals.yaml")
        .getContentAsString(StandardCharsets.UTF_8);
    assertFalse(changelog.toLowerCase(Locale.ROOT).contains("insert"));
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
}
