package com.supportpilot.agent.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class DeterministicEmbeddingModelTest {

  private final DeterministicEmbeddingModel model = new DeterministicEmbeddingModel();

  @Test
  void vectorsAreStableAndSeparateTheDailyTopic() {
    float[] sentence = model.embed("A verified customer can send 50,000 LKR in one day.");
    float[] again = model.embed("A verified customer can send 50,000 LKR in one day.");
    float[] question = model.embed("What is the policy for the daily send limit?");
    float[] warranty = model.embed("handset warranty");
    float[] warrantyQuestion = model.embed("What is the policy for a handset warranty?");
    assertEquals(384, sentence.length);
    assertEquals(384, warranty.length);
    assertTrueArray(sentence, again);
    assertTrueArray(sentence, question);
    assertEquals(1f, sentence[10]);
    for (int index = 0; index < sentence.length; index++) {
      if (index != 10) {
        assertEquals(0f, sentence[index]);
      }
    }
    assertFalse(Arrays.equals(sentence, warranty));
    assertFalse(Arrays.equals(sentence, warrantyQuestion));
    assertTrueArray(warranty, model.embed("handset warranty"));
  }

  private static void assertTrueArray(float[] left, float[] right) {
    org.junit.jupiter.api.Assertions.assertTrue(Arrays.equals(left, right));
  }
}
