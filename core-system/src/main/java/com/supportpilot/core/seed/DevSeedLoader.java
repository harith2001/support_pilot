package com.supportpilot.core.seed;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class DevSeedLoader implements ApplicationRunner {

  private final SeedService seedService;

  public DevSeedLoader(SeedService seedService) {
    this.seedService = seedService;
  }

  @Override
  public void run(ApplicationArguments args) {
    seedService.load();
  }
}
