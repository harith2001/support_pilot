package com.supportpilot.agent.rag;

import com.supportpilot.agent.config.AgentProperties;
import com.supportpilot.agent.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("dev")
public class KbReindexController {

  private final KbIngestionService ingestion;
  private final AgentProperties properties;

  public KbReindexController(KbIngestionService ingestion, AgentProperties properties) {
    this.ingestion = ingestion;
    this.properties = properties;
  }

  @PostMapping("/api/admin/kb/reindex")
  public Map<String, Integer> reindex(
      @RequestHeader(value = "X-API-Key", required = false) String apiKey) {
    if (!sameKey(apiKey, properties.coreApiKey())) {
      throw ApiException.unauthorized("API key is missing or invalid.");
    }
    return Map.of("chunks", ingestion.rebuild());
  }

  private static boolean sameKey(String provided, String expected) {
    return MessageDigest.isEqual(sha256(provided), sha256(expected));
  }

  private static byte[] sha256(String value) {
    String text = value == null ? "" : value;
    try {
      return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 is not available.", ex);
    }
  }
}
