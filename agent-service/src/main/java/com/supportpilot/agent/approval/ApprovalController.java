package com.supportpilot.agent.approval;

import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ApprovalController {

  private final ApprovalService approvalService;

  public ApprovalController(ApprovalService approvalService) {
    this.approvalService = approvalService;
  }

  @PostMapping("/api/approvals/{id}/confirm")
  public ApprovalResponse confirm(@PathVariable UUID id, Authentication authentication) {
    return approvalService.confirm(id, authentication.getName());
  }

  @PostMapping("/api/approvals/{id}/reject")
  public ApprovalResponse reject(@PathVariable UUID id, Authentication authentication) {
    return approvalService.reject(id, authentication.getName());
  }
}
