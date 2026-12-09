package com.supportpilot.agent.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.supportpilot.agent.AbstractAgentPostgresTest;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class KbSchemaTest extends AbstractAgentPostgresTest {

  @Autowired
  private JdbcClient jdbc;

  @Test
  void ragSchemaMatchesSection74() {
    assertEquals(1L, count("SELECT count(*) FROM pg_extension WHERE extname = 'vector'"));
    assertEquals(1L, count("SELECT count(*) FROM information_schema.schemata WHERE schema_name = 'rag'"));
    assertEquals(List.of("id", "content", "metadata", "embedding"), names("""
        SELECT column_name
        FROM information_schema.columns
        WHERE table_schema = 'rag' AND table_name = 'kb_chunks'
        ORDER BY ordinal_position
        """));
    assertEquals(384, jdbc.sql("""
            SELECT atttypmod
            FROM pg_attribute
            WHERE attrelid = 'rag.kb_chunks'::regclass
              AND attname = 'embedding'
              AND NOT attisdropped
            """)
        .query(Integer.class)
        .single());
    String indexDef = jdbc.sql("""
            SELECT indexdef
            FROM pg_indexes
            WHERE schemaname = 'rag' AND indexname = 'ix_kb_chunks_embedding'
            """)
        .query(String.class)
        .single();
    assertTrue(indexDef.toLowerCase(Locale.ROOT).contains("hnsw"), indexDef);
    assertTrue(indexDef.contains("vector_cosine_ops"), indexDef);
    assertEquals(List.of("conversations", "messages"), names("""
        SELECT table_name
        FROM information_schema.tables
        WHERE table_schema = 'agent' AND table_name IN ('conversations', 'messages')
        ORDER BY table_name
        """));
  }

  private Long count(String sql) {
    return jdbc.sql(sql).query(Long.class).single();
  }

  private List<String> names(String sql) {
    return jdbc.sql(sql).query((rs, row) -> rs.getString(1)).list();
  }
}
