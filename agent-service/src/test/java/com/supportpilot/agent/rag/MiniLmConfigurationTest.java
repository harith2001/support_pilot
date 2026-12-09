package com.supportpilot.agent.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.supportpilot.agent.AbstractAgentPostgresTest;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.ai.transformers.TransformersEmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Profile;

class MiniLmConfigurationTest extends AbstractAgentPostgresTest {

  @Value("${rag.embedding-model}")
  private String embeddingModelName;

  @Value("${rag.embedding-dimensions}")
  private int embeddingDimensions;

  @Autowired
  private ApplicationContext context;

  @Test
  void testProfileDoesNotConstructTheOnnxModel() throws Exception {
    assertEquals("all-MiniLM-L6-v2", embeddingModelName);
    assertEquals(384, embeddingDimensions);
    Method method = EmbeddingConfig.class.getDeclaredMethod("embeddingModel", String.class, int.class);
    Profile profile = method.getAnnotation(Profile.class);
    assertTrue(profile != null && Arrays.asList(profile.value()).contains("!test"));
    assertTrue(context.getBeansOfType(TransformersEmbeddingModel.class).isEmpty());
  }
}
