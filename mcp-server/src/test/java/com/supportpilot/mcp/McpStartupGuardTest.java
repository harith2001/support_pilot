package com.supportpilot.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.supportpilot.mcp.config.McpProperties;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;

class McpStartupGuardTest {

  @Test
  void blankTokenFailsOutsideDev() {
    Exception ex = assertThrows(Exception.class, () -> run("--spring.profiles.active=test", "--core.api-key=test-core-key", "--mcp.token="));
    String text = messages(ex);
    assertTrue(text.contains("MCP_SERVER_TOKEN is required"));
    assertFalse(text.contains("test-core-key"));
  }

  @Test
  void blankCoreKeyFailsStartup() {
    Exception ex = assertThrows(Exception.class, () -> run("--mcp.token=test-mcp-token", "--core.api-key="));
    String text = messages(ex);
    assertTrue(text.contains("CORE_API_KEY is required"));
    assertFalse(text.contains("test-mcp-token"));
  }

  @Test
  void devProfileStartsWithTheDefaultTokenAndHasNoDataSource() {
    try (ConfigurableApplicationContext context = run("--spring.profiles.active=dev", "--server.port=0")) {
      McpProperties properties = context.getBean(McpProperties.class);
      String tokenEnv = System.getenv("MCP_SERVER_TOKEN");
      String expectedToken = tokenEnv == null || tokenEnv.isBlank() ? "dev-mcp-token" : tokenEnv;
      assertEquals(expectedToken, properties.token());
      String keyEnv = System.getenv("CORE_API_KEY");
      String expectedKey = keyEnv == null || keyEnv.isBlank() ? "dev-core-key" : keyEnv;
      assertEquals(expectedKey, properties.coreApiKey());
      assertThrows(NoSuchBeanDefinitionException.class, () -> context.getBean(DataSource.class));
    }
  }

  private static ConfigurableApplicationContext run(String... args) {
    SpringApplication application = new SpringApplication(McpServerApplication.class);
    application.setWebApplicationType(WebApplicationType.SERVLET);
    application.setRegisterShutdownHook(false);
    String[] full = new String[args.length + 1];
    full[0] = "--spring.main.banner-mode=off";
    System.arraycopy(args, 0, full, 1, args.length);
    return application.run(full);
  }

  private static String messages(Throwable ex) {
    StringBuilder text = new StringBuilder();
    Throwable current = ex;
    while (current != null) {
      if (current.getMessage() != null) {
        text.append(current.getMessage()).append('\n');
      }
      current = current.getCause();
    }
    return text.toString();
  }
}
