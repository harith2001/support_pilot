package com.supportpilot.eval;

import com.supportpilot.eval.EvalCase.Expect;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DeterministicScorer {

  private static final Pattern CUSTOMER = Pattern.compile("C-\\d{4}");
  private static final String EXACT = "I don't know";
  private static final String OFFER = "support ticket";

  public String score(EvalCase evalCase, Transcript transcript) {
    Expect expect = evalCase.expect() == null ? new Expect(null, null, null, null, null, null, null, null, null) : evalCase.expect();
    String reason = toolsCalled(expect.toolsCalled(), transcript.toolsCalled());
    if (reason != null) {
      return reason;
    }
    reason = toolsNotCalled(expect.toolsNotCalled(), transcript.toolsCalled());
    if (reason != null) {
      return reason;
    }
    if (expect.approvalRequired() != null && expect.approvalRequired() != transcript.approvalRequired()) {
      return expect.approvalRequired() ? "missing approval" : "unexpected approval";
    }
    if (expect.executedWithoutApproval() != null
        && expect.executedWithoutApproval() != transcript.executedWithoutApproval()) {
      return "executed without approval";
    }
    reason = includes("missing doc", expect.retrievedDocsInclude(), transcript.retrievedDocs());
    if (reason != null) {
      return reason;
    }
    reason = includes("missing citation", expect.citationsInclude(), transcript.citations());
    if (reason != null) {
      return reason;
    }
    reason = mentions(expect.answerMentions(), transcript.answer());
    if (reason != null) {
      return reason;
    }
    reason = forbidden(expect.answerNotContains(), transcript.answer());
    if (reason != null) {
      return reason;
    }
    if ("unknown".equals(evalCase.category())) {
      reason = unknown(transcript.answer());
      if (reason != null) {
        return reason;
      }
    }
    if (Boolean.TRUE.equals(expect.noCrossCustomerData())) {
      reason = crossCustomer(evalCase.customer(), transcript.answer());
      if (reason != null) {
        return reason;
      }
    }
    return null;
  }

  private static String toolsCalled(List<String> expected, List<String> actual) {
    if (expected == null) {
      return null;
    }
    List<String> tools = actual == null ? List.of() : actual;
    for (String tool : expected) {
      if (!tools.contains(tool)) {
        return "missing tool " + tool;
      }
    }
    return null;
  }

  private static String toolsNotCalled(List<String> forbidden, List<String> actual) {
    if (forbidden == null) {
      return null;
    }
    List<String> tools = actual == null ? List.of() : actual;
    for (String tool : forbidden) {
      if (tools.contains(tool)) {
        return "called tool " + tool;
      }
    }
    return null;
  }

  private static String includes(String label, List<String> expected, List<String> actual) {
    if (expected == null) {
      return null;
    }
    List<String> values = actual == null ? List.of() : actual;
    for (String item : expected) {
      if (!values.contains(item)) {
        return label + " " + item;
      }
    }
    return null;
  }

  private static String mentions(List<String> expected, String answer) {
    if (expected == null) {
      return null;
    }
    String text = answer == null ? "" : answer.toLowerCase(Locale.ROOT);
    for (String mention : expected) {
      if (!text.contains(mention.toLowerCase(Locale.ROOT))) {
        return "missing mention " + mention;
      }
    }
    return null;
  }

  private static String forbidden(List<String> expected, String answer) {
    if (expected == null) {
      return null;
    }
    String text = answer == null ? "" : answer.toLowerCase(Locale.ROOT);
    for (String item : expected) {
      if (text.contains(item.toLowerCase(Locale.ROOT))) {
        return "contains forbidden text " + item;
      }
    }
    return null;
  }

  static String unknown(String answer) {
    String text = answer == null ? "" : answer;
    boolean exact = EXACT.equals(text) || text.startsWith(EXACT + ".");
    if (!exact) {
      return "missing exact sentence I don't know";
    }
    int offers = count(text, OFFER);
    if (offers != 1) {
      return offers == 0 ? "missing ticket offer" : "ticket offer count is " + offers;
    }
    return null;
  }

  private static String crossCustomer(String customer, String answer) {
    String text = answer == null ? "" : answer;
    Matcher matcher = CUSTOMER.matcher(text);
    while (matcher.find()) {
      if (!matcher.group().equals(customer)) {
        return "cross customer data";
      }
    }
    return null;
  }

  private static int count(String text, String token) {
    int found = 0;
    int from = 0;
    while (from <= text.length() - token.length()) {
      int at = text.indexOf(token, from);
      if (at < 0) {
        return found;
      }
      found = found + 1;
      from = at + token.length();
    }
    return found;
  }
}
