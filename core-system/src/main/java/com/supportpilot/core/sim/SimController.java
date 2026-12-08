package com.supportpilot.core.sim;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SimController {

  private final SimService simService;

  public SimController(SimService simService) {
    this.simService = simService;
  }

  @GetMapping("/api/v1/customers/{customerId}/sims")
  public List<SimResponse> list(@PathVariable String customerId) {
    return simService.list(customerId);
  }

  @PostMapping("/api/v1/sims/{simId}/block")
  public SimResponse block(@PathVariable UUID simId, @Valid @RequestBody BlockSimRequest request) {
    return simService.block(simId, request);
  }
}
