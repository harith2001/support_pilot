package com.supportpilot.agent.chat;

import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ConversationController {

  private final ChatService chatService;

  public ConversationController(ChatService chatService) {
    this.chatService = chatService;
  }

  @GetMapping("/api/conversations/{id}")
  public ConversationResponse get(@PathVariable UUID id, Authentication authentication) {
    return chatService.history(id, authentication.getName());
  }
}
