package com.supportpilot.agent.observability;

import com.supportpilot.agent.memory.ConversationRepository;
import com.supportpilot.agent.web.ApiException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class TraceService {

  private final ConversationRepository conversations;
  private final TraceRepository traces;

  public TraceService(ConversationRepository conversations, TraceRepository traces) {
    this.conversations = conversations;
    this.traces = traces;
  }

  public List<TraceStep> list(UUID conversationId, String customerId) {
    conversations
        .find(conversationId)
        .filter(row -> customerId.equals(row.customerId()))
        .orElseThrow(() -> ApiException.notFound("Conversation not found."));
    return traces.list(conversationId);
  }
}
