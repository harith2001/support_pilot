package com.supportpilot.agent.rag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class KbChunker {

  private static final Pattern HEADING = Pattern.compile("^(#{1,6}) (.+)$");

  public List<KbChunk> chunk(KbDocument document) {
    List<KbChunk> chunks = new ArrayList<>();
    for (KbSection section : splitSections(document.body())) {
      chunks.addAll(pack(document, section));
    }
    return chunks;
  }

  public List<KbSection> splitSections(String body) {
    String normalized = body == null ? "" : body.replace("\r\n", "\n").replace('\r', '\n');
    String[] lines = normalized.split("\n", -1);
    List<KbSection> sections = new ArrayList<>();
    String currentName = null;
    List<String> currentLines = new ArrayList<>();
    for (String line : lines) {
      Matcher matcher = HEADING.matcher(line);
      if (matcher.matches()) {
        if (currentName != null) {
          sections.add(new KbSection(currentName, String.join("\n", currentLines)));
        }
        currentName = matcher.group(2).trim();
        currentLines = new ArrayList<>();
      } else {
        if (currentName == null) {
          currentName = "Introduction";
        }
        currentLines.add(line);
      }
    }
    if (currentName != null) {
      sections.add(new KbSection(currentName, String.join("\n", currentLines)));
    }
    return sections;
  }

  public List<KbChunk> pack(KbDocument document, KbSection section) {
    List<String> words = words(section.text());
    List<KbChunk> chunks = new ArrayList<>();
    int start = 0;
    while (start < words.size()) {
      int remaining = words.size() - start;
      if (remaining <= 800) {
        chunks.add(toChunk(document, section.name(), words.subList(start, words.size())));
        break;
      }
      int window = largestWindow(remaining);
      int overlap = window * 15 / 100;
      chunks.add(toChunk(document, section.name(), words.subList(start, start + window)));
      start = start + window - overlap;
    }
    return chunks;
  }

  public int largestWindow(int remaining) {
    for (int window = 800; window >= 500; window--) {
      int overlap = window * 15 / 100;
      int step = window - overlap;
      int tail = remaining - step;
      if (tail > 800 || (tail >= 500 && tail <= 800)) {
        return window;
      }
    }
    return 800;
  }

  private static List<String> words(String text) {
    if (text == null || text.isBlank()) {
      return List.of();
    }
    return List.of(text.trim().split("\\s+"));
  }

  private static KbChunk toChunk(KbDocument document, String section, List<String> words) {
    Map<String, String> metadata = new LinkedHashMap<>();
    metadata.put("doc_id", document.docId());
    metadata.put("title", document.title());
    metadata.put("section", section);
    metadata.put("version", document.version());
    metadata.put("source_file", document.sourceFile());
    return new KbChunk(String.join(" ", words), Map.copyOf(metadata));
  }
}
