package com.supportpilot.agent.chat;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.net.SocketTimeoutException;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
public class ChatController {

  private static final Logger log = LoggerFactory.getLogger(ChatController.class);

  private final ChatService chatService;
  private final SseChatWriter sseChatWriter;

  public ChatController(ChatService chatService, SseChatWriter sseChatWriter) {
    this.chatService = chatService;
    this.sseChatWriter = sseChatWriter;
  }

  @PostMapping(path = "/api/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  public SseEmitter chat(
      @Valid @RequestBody ChatRequest request,
      Authentication authentication,
      HttpServletRequest httpRequest,
      HttpServletResponse httpResponse) {
    UUID requestedId = request.conversationId();
    if (requestedId != null && !ChatTurns.start(requestedId)) {
      return turnOpen();
    }
    ChatService.PreparedChat prepared;
    try {
      prepared = chatService.prepare(authentication.getName(), request);
    } catch (RuntimeException ex) {
      if (requestedId != null) {
        ChatTurns.end(requestedId);
      }
      throw ex;
    }
    if (requestedId == null && !ChatTurns.start(prepared.conversationId())) {
      return turnOpen();
    }
    httpResponse.setHeader("X-Conversation-Id", prepared.conversationId().toString());
    Object trace = httpRequest.getAttribute("traceId");
    String traceId = trace == null ? "" : trace.toString();
    SseEmitter emitter = new SseEmitter(120_000L);
    try {
      Thread.ofVirtual().start(() -> finish(emitter, prepared, traceId));
    } catch (RuntimeException ex) {
      ChatTurns.end(prepared.conversationId());
      throw ex;
    }
    return emitter;
  }

  private SseEmitter turnOpen() {
    SseEmitter emitter = new SseEmitter(120_000L);
    Thread.ofVirtual().start(() -> {
      try {
        sseChatWriter.sendError(emitter, "TURN_OPEN", "The last request is still running.");
      } catch (Exception ex) {
        log.error("The error event failed.");
      } finally {
        emitter.complete();
      }
    });
    return emitter;
  }

  private void finish(SseEmitter emitter, ChatService.PreparedChat prepared, String traceId) {
    ToolCallEvents.set(name -> sseChatWriter.sendToolCall(emitter, name));
    try {
      ChatResult result = chatService.complete(prepared);
      if (result.text() != null && !result.text().isBlank()) {
        sseChatWriter.sendToken(emitter, result.text());
      }
      if (result.citation() != null) {
        sseChatWriter.sendCitation(emitter, result.citation());
      }
      if (result.approval() != null) {
        sseChatWriter.sendApproval(emitter, result.approval());
      }
      sseChatWriter.sendDone(emitter, traceId);
    } catch (Exception ex) {
      log.error("The chat failed.", ex);
      try {
        MappedError mapped = mapFailure(ex);
        sseChatWriter.sendError(emitter, mapped.code(), mapped.message());
      } catch (Exception sendError) {
        log.error("The error event failed.");
      }
    } finally {
      try {
        ToolCallEvents.clear();
        emitter.complete();
      } finally {
        ChatTurns.end(prepared.conversationId());
      }
    }
  }

  private static MappedError mapFailure(Throwable failure) {
    Throwable current = failure;
    int depth = 0;
    while (current != null && depth < 8) {
      if (isRateLimit(current)) {
        return new MappedError("RATE_LIMIT", failureText(current));
      }
      if (isTimeout(current)) {
        return new MappedError("LLM_TIMEOUT", failureText(current));
      }
      current = current.getCause();
      depth++;
    }
    return new MappedError("CHAT_FAILED", "The request failed.");
  }

  private static boolean isTimeout(Throwable failure) {
    if (failure instanceof TimeoutException || failure instanceof SocketTimeoutException) {
      return true;
    }
    return failure.getClass().getSimpleName().endsWith("TimeoutException");
  }

  private static boolean isRateLimit(Throwable failure) {
    if (failure instanceof HttpStatusCodeException http && http.getStatusCode().value() == 429) {
      return true;
    }
    String name = failure.getClass().getSimpleName().toLowerCase(Locale.ROOT);
    return name.contains("toomanyrequests") || name.contains("ratelimit");
  }

  private static String failureText(Throwable failure) {
    String message = failure.getMessage();
    if (message == null || message.isBlank()) {
      return "The request failed.";
    }
    return message;
  }

  private record MappedError(String code, String message) {}
}
