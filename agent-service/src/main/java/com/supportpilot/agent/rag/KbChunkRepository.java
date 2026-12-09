package com.supportpilot.agent.rag;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class KbChunkRepository {

  public static final String SEARCH_SQL = """
      SELECT content, jsonb_extract_path_text(metadata, 'doc_id') AS doc_id, jsonb_extract_path_text(metadata, 'section') AS section, jsonb_extract_path_text(metadata, 'title') AS title, 1 - (embedding <=> CAST(? AS vector)) AS score
      FROM (
        SELECT content, metadata, embedding
        FROM rag.kb_chunks
        ORDER BY embedding <=> CAST(? AS vector)
        LIMIT 5
      ) nearest
      WHERE (embedding <=> CAST(? AS vector)) <= 0.5
      ORDER BY embedding <=> CAST(? AS vector)
      """;

  private final JdbcClient jdbc;
  private final ObjectMapper objectMapper;

  public KbChunkRepository(JdbcClient jdbc, ObjectMapper objectMapper) {
    this.jdbc = jdbc;
    this.objectMapper = objectMapper;
  }

  public int count() {
    Long count = jdbc.sql("SELECT count(*) FROM rag.kb_chunks").query(Long.class).single();
    return count.intValue();
  }

  public void deleteAll() {
    jdbc.sql("DELETE FROM rag.kb_chunks").update();
  }

  public void insert(String content, Map<String, String> metadata, float[] embedding) {
    if (embedding == null || embedding.length != 384) {
      throw new IllegalArgumentException("The vector length is invalid.");
    }
    String metadataJson;
    try {
      metadataJson = objectMapper.writeValueAsString(metadata);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("The chunk metadata is invalid.", ex);
    }
    jdbc.sql("""
            INSERT INTO rag.kb_chunks (id, content, metadata, embedding)
            VALUES (:id, :content, CAST(:metadata AS jsonb), CAST(:embedding AS vector))
            """)
        .param("id", UUID.randomUUID())
        .param("content", content)
        .param("metadata", metadataJson)
        .param("embedding", toVectorLiteral(embedding))
        .update();
  }

  public List<KbHit> search(float[] embedding) {
    if (embedding == null || embedding.length != 384) {
      throw new IllegalArgumentException("The vector length is invalid.");
    }
    String literal = toVectorLiteral(embedding);
    List<KbHit> hits = new ArrayList<>(jdbc.sql(SEARCH_SQL)
        .params(literal, literal, literal, literal)
        .query((rs, row) -> new KbHit(
            rs.getString("content"),
            rs.getString("doc_id"),
            rs.getString("section"),
            rs.getString("title"),
            rs.getDouble("score")))
        .list());
    hits.sort(Comparator.comparingDouble(KbHit::score).reversed().thenComparing(KbHit::docId));
    return hits;
  }

  public static String toVectorLiteral(float[] embedding) {
    StringBuilder builder = new StringBuilder("[");
    for (int index = 0; index < embedding.length; index++) {
      if (index > 0) {
        builder.append(',');
      }
      builder.append(String.format(Locale.ROOT, "%s", Float.toString(embedding[index])));
    }
    builder.append(']');
    return builder.toString();
  }
}
