package com.supportpilot.agent.rag;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class KbStartupIngestion implements ApplicationRunner {

  private final KbIngestionService ingestion;

  public KbStartupIngestion(KbIngestionService ingestion) {
    this.ingestion = ingestion;
  }

  @Override
  public void run(ApplicationArguments args) {
    ingestion.ingestIfEmpty();
  }
}
