package com.supportpilot.core.account;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccountController {

  private final AccountService accountService;

  public AccountController(AccountService accountService) {
    this.accountService = accountService;
  }

  @GetMapping("/api/v1/customers/{customerId}/accounts")
  public List<AccountResponse> list(@PathVariable String customerId) {
    return accountService.listByCustomer(customerId);
  }
}
