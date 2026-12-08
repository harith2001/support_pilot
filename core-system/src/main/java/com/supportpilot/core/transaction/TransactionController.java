package com.supportpilot.core.transaction;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TransactionController {

  private final TransactionService transactionService;

  public TransactionController(TransactionService transactionService) {
    this.transactionService = transactionService;
  }

  @GetMapping("/api/v1/accounts/{accountId}/transactions")
  public List<TransactionResponse> list(
      @PathVariable UUID accountId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
      @RequestParam(required = false) String type,
      @RequestParam(required = false) Integer limit) {
    return transactionService.list(accountId, from, to, type, limit);
  }

  @GetMapping("/api/v1/transactions/{id}")
  public TransactionResponse get(@PathVariable UUID id) {
    return transactionService.get(id);
  }
}
