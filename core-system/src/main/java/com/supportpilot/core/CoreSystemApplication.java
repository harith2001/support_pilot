package com.supportpilot.core;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class CoreSystemApplication {

  public static void main(String[] args) {
    EnvFile.load();
    SpringApplication.run(CoreSystemApplication.class, args);
  }
}
