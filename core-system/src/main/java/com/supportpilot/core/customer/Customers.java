package com.supportpilot.core.customer;

import com.supportpilot.core.web.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class Customers {

  private final JdbcClient jdbc;

  public Customers(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public boolean exists(String customerId) {
    return jdbc.sql("SELECT 1 FROM core.customers WHERE id = :id")
        .param("id", customerId)
        .query((rs, row) -> 1)
        .optional()
        .isPresent();
  }

  public void require(String customerId) {
    if (!exists(customerId)) {
      throw ApiException.notFound("Customer not found.");
    }
  }
}
