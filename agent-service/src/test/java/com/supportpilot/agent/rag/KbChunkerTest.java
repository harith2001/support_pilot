package com.supportpilot.agent.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class KbChunkerTest {

  private static final Set<String> KEYS = Set.of("doc_id", "title", "section", "version", "source_file");

  private final KbChunker chunker = new KbChunker();

  @Test
  void oneHundredWordsIsOneChunk() {
    List<KbChunk> chunks = chunker.chunk(document("# Limits\n\n" + words(100) + "\n"));
    assertEquals(1, chunks.size());
    assertEquals(words(100), chunks.get(0).content());
    assertEquals(100, chunks.get(0).content().split(" ").length);
    assertEquals("Limits", chunks.get(0).metadata().get("section"));
    assertMetadata(chunks.get(0));
  }

  @Test
  void oneThousandWordsUses588Then500() {
    List<KbChunk> chunks = chunker.chunk(document("# Limits\n\n" + words(1000) + "\n"));
    assertEquals(2, chunks.size());
    List<String> first = List.of(chunks.get(0).content().split(" "));
    List<String> second = List.of(chunks.get(1).content().split(" "));
    assertEquals(588, first.size());
    assertEquals(500, second.size());
    assertEquals(first.subList(500, 588), second.subList(0, 88));
    assertEquals("w0", first.get(0));
    assertEquals("w587", first.get(587));
    assertEquals("w500", second.get(0));
    assertEquals("w999", second.get(499));
    chunks.forEach(this::assertMetadata);
  }

  @Test
  void eightHundredFiftyWordsUsesFallback() {
    List<KbChunk> chunks = chunker.chunk(document("# Limits\n\n" + words(850) + "\n"));
    assertEquals(2, chunks.size());
    List<String> first = List.of(chunks.get(0).content().split(" "));
    List<String> second = List.of(chunks.get(1).content().split(" "));
    assertEquals(800, first.size());
    assertEquals(170, second.size());
    assertEquals(first.subList(680, 800), second.subList(0, 120));
    chunks.forEach(this::assertMetadata);
  }

  @Test
  void overlapStaysInsideOneSection() {
    String body = "# First\n\n" + words(1000) + "\n\n# Second\n\nalpha beta gamma\n";
    List<KbChunk> chunks = chunker.chunk(document(body));
    List<KbChunk> first = chunks.stream().filter(chunk -> "First".equals(chunk.metadata().get("section"))).toList();
    List<KbChunk> second = chunks.stream().filter(chunk -> "Second".equals(chunk.metadata().get("section"))).toList();
    assertEquals(2, first.size());
    assertEquals(1, second.size());
    assertEquals("alpha beta gamma", second.get(0).content());
    for (KbChunk chunk : first) {
      assertFalse(chunk.content().contains("alpha"));
      assertMetadata(chunk);
    }
    assertFalse(second.get(0).content().contains("w0"));
    assertMetadata(second.get(0));
  }

  private void assertMetadata(KbChunk chunk) {
    assertEquals(KEYS, chunk.metadata().keySet());
    assertEquals("fees-limits", chunk.metadata().get("doc_id"));
    assertEquals("Mobile money fees and limits", chunk.metadata().get("title"));
    assertEquals("1.0", chunk.metadata().get("version"));
    assertEquals("kb/fees-limits.md", chunk.metadata().get("source_file"));
  }

  private static KbDocument document(String body) {
    return new KbDocument(
        "fees-limits", "Mobile money fees and limits", "1.0", "2026-01-01", "kb/fees-limits.md", body);
  }

  private static String words(int count) {
    StringBuilder builder = new StringBuilder();
    for (int index = 0; index < count; index++) {
      if (index > 0) {
        builder.append(' ');
      }
      builder.append('w').append(index);
    }
    return builder.toString();
  }
}
