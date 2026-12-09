package com.supportpilot.agent.observability;

import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("dev")
public class TraceController {

  private final TraceService traces;

  public TraceController(TraceService traces) {
    this.traces = traces;
  }

  @GetMapping("/api/traces/{conversationId}")
  public List<TraceStep> get(@PathVariable UUID conversationId, Authentication authentication) {
    return traces.list(conversationId, authentication.getName());
  }
}
