package com.supportpilot.agent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class AgentServiceApplication {

  public static void main(String[] args) {
    EnvFile.load();
    SpringApplication.run(AgentServiceApplication.class, args);
  }
}
