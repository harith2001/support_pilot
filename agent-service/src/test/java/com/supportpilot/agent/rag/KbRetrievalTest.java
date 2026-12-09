package com.supportpilot.agent.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.supportpilot.agent.AbstractAgentPostgresTest;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class KbRetrievalTest extends AbstractAgentPostgresTest {

  @Autowired
  private KbChunkRepository repository;

  @Autowired
  private DataSource dataSource;

  @BeforeEach
  void deleteChunks() {
    repository.deleteAll();
  }

  @Test
  void cosineSearchKeepsNearRowsAndUsesTheIndex() throws Exception {
    assertTrue(KbChunkRepository.SEARCH_SQL.contains("<=>"));
    assertTrue(KbChunkRepository.SEARCH_SQL.contains("1 - (embedding <=>"));
    assertTrue(!KbChunkRepository.SEARCH_SQL.toLowerCase(java.util.Locale.ROOT).contains("order by doc_id"));
    float[] match = basis(0);
    repository.insert("alpha", metadata("a"), match);
    List<KbHit> hits = repository.search(match);
    assertEquals(1, hits.size());
    assertTrue(hits.get(0).score() >= 0.5);
    assertTrue(repository.search(basis(1)).isEmpty());

    repository.deleteAll();
    for (int index = 0; index < 6; index++) {
      repository.insert("row-" + index, metadata("d" + index), match);
    }
    assertEquals(5, repository.search(match).size());

    String plan = explain(match);
    assertTrue(plan.contains("ix_kb_chunks_embedding"), plan);
  }

  private String explain(float[] vector) throws Exception {
    String literal = KbChunkRepository.toVectorLiteral(vector);
    String sql = "EXPLAIN " + KbChunkRepository.SEARCH_SQL.replace("?", "'" + literal + "'");
    try (Connection connection = dataSource.getConnection();
        Statement statement = connection.createStatement()) {
      statement.execute("SET enable_seqscan = off");
      try (ResultSet resultSet = statement.executeQuery(sql)) {
        StringBuilder plan = new StringBuilder();
        while (resultSet.next()) {
          plan.append(resultSet.getString(1)).append('\n');
        }
        return plan.toString();
      } finally {
        statement.execute("SET enable_seqscan = on");
      }
    }
  }

  private static float[] basis(int index) {
    float[] values = new float[384];
    values[index] = 1f;
    return values;
  }

  private static Map<String, String> metadata(String docId) {
    return Map.of(
        "doc_id", docId,
        "title", "Title",
        "section", "Section",
        "version", "1.0",
        "source_file", "kb/fees-limits.md");
  }
}
