package com.supportpilot.core.seed;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("dev")
public class DevSeedController {

  private final SeedService seedService;

  public DevSeedController(SeedService seedService) {
    this.seedService = seedService;
  }

  @PostMapping("/api/v1/dev/reset-seed")
  public SeedStatus reset() {
    int customerCount = seedService.reset();
    return new SeedStatus("SEEDED", customerCount);
  }
}
