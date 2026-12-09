package com.supportpilot.agent.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportpilot.agent.rag.Citation;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
public class SseChatWriter {

  private final ObjectMapper objectMapper;

  public SseChatWriter(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public void sendToken(SseEmitter emitter, String text) throws IOException {
    emitter.send(SseEmitter.event().name("token").data(objectMapper.writeValueAsString(new TokenFrame(text))));
  }

  public void sendCitation(SseEmitter emitter, Citation citation) throws IOException {
    emitter.send(SseEmitter.event().name("citation").data(objectMapper.writeValueAsString(citation)));
  }

  public void sendDone(SseEmitter emitter, String traceId) throws IOException {
    emitter.send(SseEmitter.event().name("done").data(objectMapper.writeValueAsString(new DoneFrame(traceId))));
  }

  public void sendError(SseEmitter emitter) throws IOException {
    emitter.send(SseEmitter.event()
        .name("error")
        .data(objectMapper.writeValueAsString(new ErrorFrame("CHAT_FAILED", "The request failed."))));
  }

  private record TokenFrame(String text) {}

  private record DoneFrame(String traceId) {}

  private record ErrorFrame(String code, String message) {}
}
