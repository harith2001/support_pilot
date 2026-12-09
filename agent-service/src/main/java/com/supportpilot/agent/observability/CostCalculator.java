package com.supportpilot.agent.observability;

import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class CostCalculator {

  private final String model;
  private final BigDecimal promptPrice;
  private final BigDecimal completionPrice;

  @Autowired
  public CostCalculator(
      @Value("${llm.api-key:}") String apiKey,
      @Value("${llm.model:}") String configuredModel,
      @Value("${llm.prices.stub.prompt:0}") String stubPrompt,
      @Value("${llm.prices.stub.completion:0}") String stubCompletion,
      @Value("${llm.prices.default.prompt:0.000001}") String defaultPrompt,
      @Value("${llm.prices.default.completion:0.000002}") String defaultCompletion,
      org.springframework.core.env.Environment environment) {
    String selected = blank(apiKey) || blank(configuredModel) ? "stub" : configuredModel;
    boolean ownRow = !"stub".equals(selected)
        && environment.containsProperty("llm.prices." + selected + ".prompt")
        && environment.containsProperty("llm.prices." + selected + ".completion");
    String prompt = "stub".equals(selected)
        ? stubPrompt
        : (ownRow ? environment.getProperty("llm.prices." + selected + ".prompt") : defaultPrompt);
    String completion = "stub".equals(selected)
        ? stubCompletion
        : (ownRow ? environment.getProperty("llm.prices." + selected + ".completion") : defaultCompletion);
    this.model = selected;
    this.promptPrice = new BigDecimal(prompt);
    this.completionPrice = new BigDecimal(completion);
  }

  public CostCalculator(String model, BigDecimal promptPrice, BigDecimal completionPrice) {
    this.model = blank(model) ? "stub" : model;
    this.promptPrice = promptPrice;
    this.completionPrice = completionPrice;
  }

  public BigDecimal cost(int promptTokens, int completionTokens) {
    if ("stub".equals(model)) {
      return BigDecimal.ZERO.setScale(6);
    }
    return promptPrice.multiply(BigDecimal.valueOf(promptTokens))
        .add(completionPrice.multiply(BigDecimal.valueOf(completionTokens)))
        .setScale(6);
  }

  public static int tokens(String text) {
    int chars = text == null ? 0 : text.length();
    return (chars + 3) / 4;
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }
}
