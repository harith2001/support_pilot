package com.supportpilot.agent.chat;

import com.supportpilot.agent.rag.Citation;
import java.time.Instant;
import java.util.UUID;

public record ChatResult(String text, Citation citation, ApprovalNotice approval) {

  public ChatResult(String text, Citation citation) {
    this(text, citation, null);
  }

  public record ApprovalNotice(UUID approvalId, String tool, String summary, Instant expiresAt) {}
}
