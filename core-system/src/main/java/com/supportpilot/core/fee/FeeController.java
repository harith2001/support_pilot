package com.supportpilot.core.fee;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class FeeController {

  private final FeeService feeService;

  public FeeController(FeeService feeService) {
    this.feeService = feeService;
  }

  @PostMapping("/api/v1/fees/quote")
  public FeeQuoteResponse quote(@Valid @RequestBody FeeQuoteRequest request) {
    return feeService.quote(request);
  }
}
