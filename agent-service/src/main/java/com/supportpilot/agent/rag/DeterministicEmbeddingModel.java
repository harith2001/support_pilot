package com.supportpilot.agent.rag;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

public class DeterministicEmbeddingModel implements EmbeddingModel {

  static final int DIMENSIONS = 384;
  private static final int TOPIC_INDEX = 10;
  private static final String DAILY_SENTENCE = "a verified customer can send 50,000 lkr in one day.";
  private static final Pattern DAILY = Pattern.compile("\\bdaily\\b");
  private static final Pattern WARRANTY = Pattern.compile("\\bwarranty\\b");

  @Override
  public EmbeddingResponse call(EmbeddingRequest request) {
    List<String> inputs = request.getInstructions();
    List<Embedding> embeddings = new ArrayList<>();
    for (int index = 0; index < inputs.size(); index++) {
      embeddings.add(new Embedding(vector(inputs.get(index)), index));
    }
    return new EmbeddingResponse(embeddings);
  }

  @Override
  public float[] embed(Document document) {
    String text = document == null || document.getText() == null ? "" : document.getText();
    return vector(text);
  }

  @Override
  public int dimensions() {
    return DIMENSIONS;
  }

  private static float[] vector(String text) {
    String source = text == null ? "" : text;
    String lower = source.toLowerCase(Locale.ROOT);
    if ("handset warranty".equals(lower) || WARRANTY.matcher(lower).find()) {
      return unitHash(source);
    }
    if (DAILY.matcher(lower).find() || DAILY_SENTENCE.equals(lower)) {
      return basis();
    }
    return unitHash(source);
  }

  private static float[] basis() {
    float[] values = new float[DIMENSIONS];
    values[TOPIC_INDEX] = 1f;
    return values;
  }

  private static float[] unitHash(String text) {
    float[] values = new float[DIMENSIONS];
    byte[] material = text.getBytes(StandardCharsets.UTF_8);
    int filled = 0;
    int counter = 0;
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      while (filled < DIMENSIONS) {
        digest.reset();
        digest.update(material);
        digest.update(ByteBuffer.allocate(4).putInt(counter).array());
        counter = counter + 1;
        byte[] block = digest.digest();
        for (int offset = 0; offset + 1 < block.length && filled < DIMENSIONS; offset = offset + 2) {
          int sample = ((block[offset] & 0xff) << 8) | (block[offset + 1] & 0xff);
          values[filled] = (sample / 65535f) * 2f - 1f;
          filled = filled + 1;
        }
      }
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("The hash algorithm is missing.", ex);
    }
    double sum = 0d;
    for (float value : values) {
      sum = sum + (double) value * value;
    }
    double norm = Math.sqrt(sum);
    if (norm == 0d) {
      values[0] = 1f;
      return values;
    }
    for (int index = 0; index < values.length; index++) {
      values[index] = (float) (values[index] / norm);
    }
    if (isBasis(values)) {
      values[TOPIC_INDEX] = 0f;
      values[0] = 1f;
    }
    return values;
  }

  private static boolean isBasis(float[] values) {
    if (values[TOPIC_INDEX] != 1f) {
      return false;
    }
    for (int index = 0; index < values.length; index++) {
      if (index != TOPIC_INDEX && values[index] != 0f) {
        return false;
      }
    }
    return true;
  }
}
