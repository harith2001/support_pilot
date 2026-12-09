package com.supportpilot.agent.rag;

import com.supportpilot.agent.observability.TraceRecorder;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;

@Service
public class KbSearchService {

  private final EmbeddingModel embeddingModel;
  private final KbChunkRepository repository;
  private final TraceRecorder traces;

  public KbSearchService(EmbeddingModel embeddingModel, KbChunkRepository repository, TraceRecorder traces) {
    this.embeddingModel = embeddingModel;
    this.repository = repository;
    this.traces = traces;
  }

  public List<KbHit> search(String query) {
    String text = query == null ? "" : query;
    long start = System.nanoTime();
    List<KbHit> hits = repository.search(embeddingModel.embed(text));
    int latency = latencyMs(start);
    String ids = hits.stream().map(KbHit::docId).collect(Collectors.joining(","));
    traces.retrieval("search_knowledge_base", text, ids, latency);
    return hits;
  }

  private static int latencyMs(long start) {
    return (int) Math.min(Integer.MAX_VALUE, (System.nanoTime() - start) / 1_000_000L);
  }
}
