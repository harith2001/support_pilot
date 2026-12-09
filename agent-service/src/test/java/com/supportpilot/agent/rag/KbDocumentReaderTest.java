package com.supportpilot.agent.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class KbDocumentReaderTest {

  private static final String SHARED = "A verified customer can send 50,000 LKR in one day.";
  private static final String OLD_FEE =
      "Before 2026-03-01, Nova Mobile charged 500 LKR for an international transfer of 50,000 LKR.";
  private static final String NEW_FEE =
      "From 2026-03-01, Nova Mobile charges 750 LKR for an international transfer of 50,000 LKR.";

  @Test
  void loaderReturnsTheFifteenDocuments() {
    Map<String, KbDocument> documents = new KbMarkdownLoader("kb").load().stream()
        .collect(Collectors.toMap(KbDocument::docId, Function.identity()));
    assertEquals(KbMarkdownLoader.EXPECTED_IDS, documents.keySet());
    expect(documents, "fees-limits", "Mobile money fees and limits", "1.0", "2026-01-01");
    expect(documents, "international-transfer", "International transfer rules and fees", "2.0", "2026-03-01");
    expect(documents, "dispute-process", "How disputes work", "1.0", "2026-01-01");
    expect(documents, "double-charge", "Duplicate charge handling", "1.0", "2026-01-01");
    expect(documents, "sim-lost-stolen", "Lost or stolen SIM", "1.0", "2026-01-01");
    expect(documents, "sim-swap-security", "SIM swap rules", "1.0", "2026-01-01");
    expect(documents, "kyc-tiers", "KYC tiers", "1.0", "2026-01-01");
    expect(documents, "account-limits", "Daily and monthly limits", "1.0", "2026-01-01");
    expect(documents, "failed-transactions", "Failed transaction handling", "1.0", "2026-01-01");
    expect(documents, "data-roaming", "Data plans and roaming", "1.0", "2026-01-01");
    expect(documents, "bill-payments", "Bill payment rules", "1.0", "2026-01-01");
    expect(documents, "fraud-awareness", "Common scams", "1.0", "2026-01-01");
    expect(documents, "complaints-sla", "Complaint service levels", "1.0", "2026-01-01");
    expect(documents, "account-closure", "Closure and dormancy rules", "1.0", "2026-01-01");
    expect(documents, "privacy-statement", "Data handling summary", "1.0", "2026-01-01");
    assertEquals(
        2L,
        documents.values().stream().filter(document -> document.body().contains(SHARED)).count());
    assertEquals(
        ListOf("fees-limits", "account-limits"),
        documents.values().stream()
            .filter(document -> document.body().contains(SHARED))
            .map(KbDocument::docId)
            .sorted()
            .toList());
    for (KbDocument document : documents.values()) {
      String text = (document.title() + "\n" + document.body()).toLowerCase(Locale.ROOT);
      assertFalse(text.contains("warranty"));
      if (!"international-transfer".equals(document.docId())) {
        assertFalse(document.body().contains(OLD_FEE));
        assertFalse(document.body().contains(NEW_FEE));
      }
    }
    KbDocument transfer = documents.get("international-transfer");
    assertEquals(1, count(transfer.body(), OLD_FEE));
    assertEquals(1, count(transfer.body(), NEW_FEE));
  }

  private static void expect(Map<String, KbDocument> documents, String docId, String title, String version, String date) {
    KbDocument document = documents.get(docId);
    assertEquals(title, document.title());
    assertEquals(version, document.version());
    assertEquals(date, document.effectiveDate());
    assertEquals("kb/" + docId + ".md", document.sourceFile());
  }

  private static int count(String body, String sentence) {
    int found = 0;
    int from = 0;
    while (true) {
      int index = body.indexOf(sentence, from);
      if (index < 0) {
        return found;
      }
      found = found + 1;
      from = index + sentence.length();
    }
  }

  private static java.util.List<String> ListOf(String first, String second) {
    return java.util.List.of(first, second).stream().sorted().toList();
  }
}
