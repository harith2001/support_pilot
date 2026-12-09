package com.supportpilot.eval;

public final class FaithfulnessJudge {

  public static final String SKIPPED = "skipped";
  public static final double TEMPERATURE = 0.0;

  private final JudgeModel model;

  public FaithfulnessJudge(JudgeModel model) {
    this.model = model;
  }

  public Outcome assess(boolean checksPassed, String category, String apiKey, Transcript transcript) {
    if (!checksPassed || !"policy_qa".equals(category)) {
      return Outcome.idle();
    }
    if (apiKey == null || apiKey.isBlank()) {
      return Outcome.bypass();
    }
    try {
      String verdict = model.score(transcript, TEMPERATURE);
      if (verdict != null && verdict.toLowerCase(java.util.Locale.ROOT).startsWith("pass")) {
        return Outcome.accepted();
      }
      return Outcome.rejected(verdict == null || verdict.isBlank() ? "judge fail" : verdict);
    } catch (RuntimeException ex) {
      String message = ex.getMessage() == null || ex.getMessage().isBlank() ? "judge error" : ex.getMessage();
      return Outcome.rejected(message);
    }
  }

  public interface JudgeModel {
    String score(Transcript transcript, double temperature);
  }

  public record Outcome(boolean ran, boolean skipped, boolean passed, String reason) {
    static Outcome idle() {
      return new Outcome(false, false, true, null);
    }

    static Outcome bypass() {
      return new Outcome(false, true, true, null);
    }

    static Outcome accepted() {
      return new Outcome(true, false, true, null);
    }

    static Outcome rejected(String reason) {
      return new Outcome(true, false, false, reason);
    }
  }
}
