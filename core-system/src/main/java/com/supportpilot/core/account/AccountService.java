package com.supportpilot.core.account;

import com.supportpilot.core.customer.Customers;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class AccountService {

  private final JdbcClient jdbc;
  private final Customers customers;

  public AccountService(JdbcClient jdbc, Customers customers) {
    this.jdbc = jdbc;
    this.customers = customers;
  }

  public List<AccountResponse> listByCustomer(String customerId) {
    customers.require(customerId);
    return jdbc.sql("""
            SELECT a.id, a.customer_id, a.currency, a.balance, a.daily_limit, a.status, c.kyc_tier
            FROM core.accounts a
            JOIN core.customers c ON c.id = a.customer_id
            WHERE a.customer_id = :customerId
            ORDER BY a.id
            """)
        .param("customerId", customerId)
        .query(this::map)
        .list();
  }

  private AccountResponse map(ResultSet rs, int row) throws SQLException {
    String currency = rs.getString("currency");
    return new AccountResponse(
        rs.getObject("id", UUID.class),
        rs.getString("customer_id"),
        currency == null ? null : currency.trim(),
        rs.getBigDecimal("balance"),
        rs.getBigDecimal("daily_limit"),
        rs.getString("status"),
        rs.getInt("kyc_tier"));
  }
}
