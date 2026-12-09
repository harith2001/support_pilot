package com.supportpilot.agent.chat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.agent.memory.ConversationRepository;
import com.supportpilot.agent.memory.MemoryWindow;
import com.supportpilot.agent.memory.MessageRepository;
import com.supportpilot.agent.memory.StoredMessage;
import com.supportpilot.agent.memory.TurnContext;
import com.supportpilot.agent.prompt.SystemPrompt;
import com.supportpilot.agent.rag.Citation;
import com.supportpilot.agent.rag.KbHit;
import com.supportpilot.agent.rag.KbSearchSession;
import com.supportpilot.agent.web.ApiException;
import java.util.List;
import java.util.UUID;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.stereotype.Service;

@Service
public class ChatService {

  public static final String UNKNOWN_ANSWER = "I don't know";

  public record PreparedChat(UUID conversationId, String customerId, String message) {}

  private final ConversationRepository conversations;
  private final MessageRepository messages;
  private final MemoryWindow memoryWindow;
  private final ChatClient chatClient;
  private final SystemPrompt systemPrompt;
  private final ObjectMapper objectMapper;

  public ChatService(
      ConversationRepository conversations,
      MessageRepository messages,
      MemoryWindow memoryWindow,
      ChatClient chatClient,
      SystemPrompt systemPrompt,
      ObjectMapper objectMapper) {
    this.conversations = conversations;
    this.messages = messages;
    this.memoryWindow = memoryWindow;
    this.chatClient = chatClient;
    this.systemPrompt = systemPrompt;
    this.objectMapper = objectMapper;
  }

  public PreparedChat prepare(String customerId, ChatRequest request) {
    String message = request.message();
    if (message == null || message.isBlank() || message.length() > 4000) {
      throw ApiException.badRequest("The request is invalid.");
    }
    UUID conversationId = request.conversationId();
    if (conversationId == null) {
      conversationId = conversations.insert(customerId).id();
    } else {
      conversations
          .find(conversationId)
          .filter(row -> customerId.equals(row.customerId()))
          .orElseThrow(() -> ApiException.notFound("Conversation not found."));
    }
    messages.insertUser(conversationId, message);
    return new PreparedChat(conversationId, customerId, message);
  }

  public ChatResult complete(PreparedChat prepared) {
    TurnContext.set(prepared.customerId(), prepared.conversationId());
    try {
      List<StoredMessage> window = messages.last(prepared.conversationId());
      List<Message> prior = memoryWindow.toPriorMessages(window.subList(0, window.size() - 1));
      var spec = chatClient.prompt().system(systemPrompt.text());
      if (!prior.isEmpty()) {
        spec = spec.messages(prior);
      }
      String answer = spec.user(prepared.message()).call().content();
      if (KbSearchSession.searchRan() && KbSearchSession.get().isEmpty()) {
        answer = UNKNOWN_ANSWER;
      }
      messages.insertAssistant(prepared.conversationId(), answer);
      return new ChatResult(answer, citationFrom(answer));
    } finally {
      KbSearchSession.clear();
      TurnContext.clear();
    }
  }

  public Citation citationFrom(String answer) {
    if (UNKNOWN_ANSWER.equals(answer)) {
      return null;
    }
    List<KbHit> hits = KbSearchSession.get();
    if (hits.isEmpty()) {
      return null;
    }
    KbHit first = hits.get(0);
    String marker = "[kb:" + first.docId() + "]";
    if (answer != null && answer.contains(marker)) {
      return new Citation(first.docId(), first.section(), first.title());
    }
    return null;
  }

  public ConversationResponse history(UUID id, String customerId) {
    ConversationRepository.ConversationRow conversation = conversations
        .find(id)
        .filter(row -> customerId.equals(row.customerId()))
        .orElseThrow(() -> ApiException.notFound("Conversation not found."));
    List<MessageResponse> rows = messages.history(id).stream().map(this::toResponse).toList();
    return new ConversationResponse(conversation.id(), conversation.customerId(), conversation.createdAt(), rows);
  }

  private MessageResponse toResponse(StoredMessage message) {
    return new MessageResponse(
        message.id(),
        message.role(),
        message.content(),
        readJson(message.toolCallsJson()),
        message.toolCallId(),
        message.createdAt());
  }

  private JsonNode readJson(String json) {
    if (json == null || json.isBlank()) {
      return null;
    }
    try {
      return objectMapper.readTree(json);
    } catch (Exception ex) {
      throw new IllegalStateException("The tool call JSON is invalid.", ex);
    }
  }
}
