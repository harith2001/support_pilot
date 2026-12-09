package com.supportpilot.mcp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class McpServerApplication {

  public static void main(String[] args) {
    EnvFile.load();
    SpringApplication.run(McpServerApplication.class, args);
  }
}
