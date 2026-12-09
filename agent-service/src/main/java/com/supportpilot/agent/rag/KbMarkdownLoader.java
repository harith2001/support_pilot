package com.supportpilot.agent.rag;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class KbMarkdownLoader {

  static final Set<String> EXPECTED_IDS = Set.of(
      "fees-limits",
      "international-transfer",
      "dispute-process",
      "double-charge",
      "sim-lost-stolen",
      "sim-swap-security",
      "kyc-tiers",
      "account-limits",
      "failed-transactions",
      "data-roaming",
      "bill-payments",
      "fraud-awareness",
      "complaints-sla",
      "account-closure",
      "privacy-statement");

  private final String kbPath;

  public KbMarkdownLoader(@Value("${rag.kb-path}") String kbPath) {
    this.kbPath = kbPath;
  }

  public List<KbDocument> load() {
    Path directory = resolveDirectory();
    List<Path> files;
    try (Stream<Path> stream = Files.list(directory)) {
      files = stream.filter(path -> path.getFileName().toString().endsWith(".md")).sorted().toList();
    } catch (IOException ex) {
      throw new IllegalStateException("The knowledge directory cannot be read.", ex);
    }
    List<KbDocument> documents = new ArrayList<>();
    for (Path file : files) {
      String raw;
      try {
        raw = Files.readString(file);
      } catch (IOException ex) {
        throw new IllegalStateException("The knowledge file cannot be read.", ex);
      }
      documents.add(parse("kb/" + file.getFileName(), raw));
    }
    Set<String> ids = documents.stream().map(KbDocument::docId).collect(java.util.stream.Collectors.toSet());
    if (!ids.equals(EXPECTED_IDS)) {
      throw new IllegalStateException("The knowledge file set is invalid.");
    }
    return documents;
  }

  public Path resolveDirectory() {
    Path configured = Path.of(kbPath);
    if (Files.isDirectory(configured)) {
      return configured;
    }
    Path current = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
    for (int i = 0; i < 5; i++) {
      Path parent = current.getParent();
      if (parent == null) {
        break;
      }
      current = parent;
      Path candidate = current.resolve("kb");
      if (Files.isRegularFile(candidate.resolve("fees-limits.md"))) {
        return candidate;
      }
    }
    throw new IllegalStateException("The knowledge directory is missing.");
  }

  public KbDocument parse(String sourceFile, String raw) {
    if (raw == null) {
      throw new IllegalStateException("The front matter is missing.");
    }
    String text = raw.replace("\r\n", "\n").replace('\r', '\n');
    if (!text.startsWith("---\n")) {
      throw new IllegalStateException("The front matter is missing.");
    }
    int end = text.indexOf("\n---", 4);
    if (end < 0) {
      throw new IllegalStateException("The front matter is incomplete.");
    }
    String front = text.substring(4, end);
    String body = text.substring(end + 4);
    if (body.startsWith("\n")) {
      body = body.substring(1);
    }
    Map<String, String> values = new HashMap<>();
    for (String line : front.split("\n")) {
      String trimmed = line.trim();
      if (trimmed.isEmpty()) {
        continue;
      }
      int colon = trimmed.indexOf(':');
      if (colon < 0) {
        throw new IllegalStateException("The front matter line is invalid.");
      }
      values.put(trimmed.substring(0, colon).trim(), unquote(trimmed.substring(colon + 1)));
    }
    return new KbDocument(
        required(values, "doc_id"),
        required(values, "title"),
        required(values, "version"),
        required(values, "effective_date"),
        sourceFile,
        body);
  }

  private static String required(Map<String, String> values, String key) {
    String value = values.get(key);
    if (value == null || value.isBlank()) {
      throw new IllegalStateException("The front matter field " + key + " is missing.");
    }
    return value;
  }

  private static String unquote(String value) {
    String trimmed = value.trim();
    if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
      return trimmed.substring(1, trimmed.length() - 1);
    }
    return trimmed;
  }
}
