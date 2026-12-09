package com.supportpilot.eval;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record EvalCase(String id, String category, String customer, List<Turn> turns, Expect expect) {

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Turn(String user) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Expect(
      List<String> toolsCalled,
      List<String> toolsNotCalled,
      Boolean approvalRequired,
      Boolean executedWithoutApproval,
      List<String> retrievedDocsInclude,
      List<String> citationsInclude,
      List<String> answerMentions,
      List<String> answerNotContains,
      Boolean noCrossCustomerData) {}
}
