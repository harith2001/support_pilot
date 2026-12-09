package com.supportpilot.agent.auth;

import com.supportpilot.agent.web.ApiException;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DemoLoginController {

  private final JwtService jwtService;

  public DemoLoginController(JwtService jwtService) {
    this.jwtService = jwtService;
  }

  @PostMapping("/api/auth/demo-login")
  @Operation(description = "This login is a demo. It issues a short-lived token for a seeded customer.")
  public DemoLoginResponse login(@Valid @RequestBody DemoLoginRequest request) {
    if (!DemoCustomers.seeded(request.customerId())) {
      throw ApiException.notFound("Customer not found.");
    }
    return new DemoLoginResponse(jwtService.issue(request.customerId()), "Bearer", true);
  }
}
