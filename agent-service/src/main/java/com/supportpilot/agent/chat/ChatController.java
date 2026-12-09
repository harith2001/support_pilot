package com.supportpilot.agent.chat;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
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
    ChatService.PreparedChat prepared = chatService.prepare(authentication.getName(), request);
    httpResponse.setHeader("X-Conversation-Id", prepared.conversationId().toString());
    Object trace = httpRequest.getAttribute("traceId");
    String traceId = trace == null ? "" : trace.toString();
    SseEmitter emitter = new SseEmitter(120_000L);
    Thread.ofVirtual().start(() -> finish(emitter, prepared, traceId));
    return emitter;
  }

  private void finish(SseEmitter emitter, ChatService.PreparedChat prepared, String traceId) {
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
        sseChatWriter.sendError(emitter);
      } catch (Exception sendError) {
        log.error("The error event failed.");
      }
    } finally {
      emitter.complete();
    }
  }
}
