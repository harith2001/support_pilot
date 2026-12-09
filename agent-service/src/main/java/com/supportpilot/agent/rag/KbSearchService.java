package com.supportpilot.agent.rag;

import java.util.List;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;

@Service
public class KbSearchService {

  private final EmbeddingModel embeddingModel;
  private final KbChunkRepository repository;

  public KbSearchService(EmbeddingModel embeddingModel, KbChunkRepository repository) {
    this.embeddingModel = embeddingModel;
    this.repository = repository;
  }

  public List<KbHit> search(String query) {
    String text = query == null ? "" : query;
    return repository.search(embeddingModel.embed(text));
  }
}
