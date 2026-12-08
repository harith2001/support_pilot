package com.supportpilot.core;

import com.supportpilot.core.seed.SeedService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@ActiveProfiles("dev")
@AutoConfigureMockMvc
public abstract class DevIntegrationTest extends AbstractPostgresTest {

  protected static final String DEV_API_KEY = "dev-core-key";

  @Autowired
  protected MockMvc mockMvc;

  @Autowired
  protected SeedService seedService;

  @Autowired
  protected JdbcClient jdbc;
}
