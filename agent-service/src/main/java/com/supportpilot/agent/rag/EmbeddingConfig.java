package com.supportpilot.agent.rag;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.transformers.TransformersEmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;

@Configuration
public class EmbeddingConfig {

  @Bean
  @Profile("!test")
  EmbeddingModel embeddingModel(
      @Value("${rag.embedding-model}") String modelName,
      @Value("${rag.embedding-dimensions}") int dimensions) throws Exception {
    if (!"all-MiniLM-L6-v2".equals(modelName)) {
      throw new IllegalStateException("The embedding model is invalid.");
    }
    if (dimensions != 384) {
      throw new IllegalStateException("The embedding dimension is invalid.");
    }
    TransformersEmbeddingModel model = new TransformersEmbeddingModel();
    model.afterPropertiesSet();
    return model;
  }

  @Bean
  @Primary
  @Profile("test")
  EmbeddingModel deterministicEmbeddingModel() {
    return new DeterministicEmbeddingModel();
  }
}
