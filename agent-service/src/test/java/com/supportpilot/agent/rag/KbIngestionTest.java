package com.supportpilot.agent.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.supportpilot.agent.AbstractAgentPostgresTest;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

class KbIngestionTest extends AbstractAgentPostgresTest {

  @Autowired
  private JdbcClient jdbc;

  @Autowired
  private KbIngestionService ingestion;

  @Autowired
  private KbChunkRepository repository;

  @Autowired
  private KbMarkdownLoader loader;

  @Autowired
  private KbChunker chunker;

  @Autowired
  private PlatformTransactionManager transactionManager;

  @Test
  void ingestIfEmptyInsertsOnce() throws Exception {
    jdbc.sql("DELETE FROM rag.kb_chunks").update();
    int inserted = ingestion.ingestIfEmpty();
    assertTrue(inserted > 0);
    assertEquals(inserted, repository.count());
    ingestion.ingestIfEmpty();
    assertEquals(inserted, repository.count());
    List<Row> rows = jdbc.sql("""
            SELECT metadata::text AS metadata, embedding::text AS embedding
            FROM rag.kb_chunks
            """)
        .query((rs, row) -> new Row(rs.getString("metadata"), rs.getString("embedding")))
        .list();
    assertEquals(inserted, rows.size());
    for (Row row : rows) {
      JsonNode metadata = objectMapper.readTree(row.metadata());
      Set<String> keys = new HashSet<>();
      metadata.fieldNames().forEachRemaining(keys::add);
      assertEquals(Set.of("doc_id", "title", "section", "version", "source_file"), keys);
      String sourceFile = metadata.get("source_file").asText();
      assertTrue(sourceFile.startsWith("kb/"));
      assertTrue(sourceFile.endsWith(".md"));
      assertFalse(sourceFile.contains("\\"));
      assertFalse(metadata.has("effective_date"));
      assertEquals(384, vectorLength(row.embedding()));
    }
  }

  @Test
  void rebuildRollsBackWhenEmbedFails() {
    jdbc.sql("DELETE FROM rag.kb_chunks").update();
    int before = ingestion.ingestIfEmpty();
    assertTrue(before > 0);
    KbIngestionService failing = new KbIngestionService(
        loader, chunker, repository, new FailingEmbeddingModel(), transactionManager);
    assertThrows(IllegalStateException.class, failing::rebuild);
    assertEquals(before, repository.count());
  }

  private static int vectorLength(String embedding) {
    String raw = embedding.trim();
    if (raw.startsWith("[") && raw.endsWith("]")) {
      raw = raw.substring(1, raw.length() - 1);
    }
    if (raw.isBlank()) {
      return 0;
    }
    return raw.split(",").length;
  }

  private record Row(String metadata, String embedding) {}

  private static final class FailingEmbeddingModel implements EmbeddingModel {

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
      throw new IllegalStateException("The embed failed.");
    }

    @Override
    public float[] embed(Document document) {
      throw new IllegalStateException("The embed failed.");
    }

    @Override
    public int dimensions() {
      return 384;
    }
  }
}
