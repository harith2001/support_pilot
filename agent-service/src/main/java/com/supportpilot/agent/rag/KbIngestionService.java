package com.supportpilot.agent.rag;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class KbIngestionService {

  private final KbMarkdownLoader loader;
  private final KbChunker chunker;
  private final KbChunkRepository repository;
  private final EmbeddingModel embeddingModel;
  private final TransactionTemplate transactionTemplate;

  public KbIngestionService(
      KbMarkdownLoader loader,
      KbChunker chunker,
      KbChunkRepository repository,
      EmbeddingModel embeddingModel,
      PlatformTransactionManager transactionManager) {
    this.loader = loader;
    this.chunker = chunker;
    this.repository = repository;
    this.embeddingModel = embeddingModel;
    this.transactionTemplate = new TransactionTemplate(transactionManager);
  }

  public int ingestIfEmpty() {
    int count = repository.count();
    if (count == 0) {
      return ingestAll();
    }
    return count;
  }

  public int rebuild() {
    Integer count = transactionTemplate.execute(status -> {
      repository.deleteAll();
      return writeAll();
    });
    return count == null ? 0 : count;
  }

  public int ingestAll() {
    Integer count = transactionTemplate.execute(status -> writeAll());
    return count == null ? 0 : count;
  }

  private int writeAll() {
    List<KbChunk> chunks = new ArrayList<>();
    for (KbDocument document : loader.load()) {
      chunks.addAll(chunker.chunk(document));
    }
    for (KbChunk chunk : chunks) {
      String input = chunk.metadata().get("title")
          + "\n"
          + chunk.metadata().get("section")
          + "\n"
          + chunk.content();
      float[] embedding = embeddingModel.embed(input);
      repository.insert(chunk.content(), chunk.metadata(), embedding);
    }
    return chunks.size();
  }
}
