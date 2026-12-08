package com.supportpilot.core.transaction;

import com.supportpilot.core.db.JdbcTimes;
import com.supportpilot.core.web.ApiException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class TransactionService {

  static final Set<String> TYPES =
      Set.of("TRANSFER_OUT", "TRANSFER_IN", "BILL_PAY", "TOPUP", "FEE", "REFUND");

  private final JdbcClient jdbc;

  public TransactionService(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public List<TransactionResponse> list(
      UUID accountId, Instant from, Instant to, String type, Integer limit) {
    if (!accountExists(accountId)) {
      throw ApiException.notFound("Account not found.");
    }
    int rowLimit = limit == null ? 10 : limit;
    if (rowLimit < 1 || rowLimit > 50) {
      throw ApiException.badRequest("The limit is not between 1 and 50.");
    }
    if (from != null && to != null && from.isAfter(to)) {
      throw ApiException.badRequest("The from time is after the to time.");
    }
    if (type != null && !TYPES.contains(type)) {
      throw ApiException.badRequest("The transaction type is invalid.");
    }

    StringBuilder sql = new StringBuilder("""
        SELECT id, account_id, type, amount, fee, counterparty, memo, status, reference, created_at
        FROM core.transactions
        WHERE account_id = :accountId
        """);
    if (from != null) {
      sql.append(" AND created_at >= :fromTime");
    }
    if (to != null) {
      sql.append(" AND created_at <= :toTime");
    }
    if (type != null) {
      sql.append(" AND type = :txType");
    }
    sql.append(" ORDER BY created_at DESC, id DESC LIMIT :rowLimit");

    JdbcClient.StatementSpec spec =
        jdbc.sql(sql.toString()).param("accountId", accountId).param("rowLimit", rowLimit);
    if (from != null) {
      spec = spec.param("fromTime", JdbcTimes.offset(from));
    }
    if (to != null) {
      spec = spec.param("toTime", JdbcTimes.offset(to));
    }
    if (type != null) {
      spec = spec.param("txType", type);
    }
    return spec.query(this::map).list();
  }

  public TransactionResponse get(UUID id) {
    return jdbc.sql("""
            SELECT id, account_id, type, amount, fee, counterparty, memo, status, reference, created_at
            FROM core.transactions
            WHERE id = :id
            """)
        .param("id", id)
        .query(this::map)
        .optional()
        .orElseThrow(() -> ApiException.notFound("Transaction not found."));
  }

  private boolean accountExists(UUID accountId) {
    return jdbc.sql("SELECT 1 FROM core.accounts WHERE id = :id")
        .param("id", accountId)
        .query((rs, row) -> 1)
        .optional()
        .isPresent();
  }

  private TransactionResponse map(ResultSet rs, int row) throws SQLException {
    return new TransactionResponse(
        rs.getObject("id", UUID.class),
        rs.getObject("account_id", UUID.class),
        rs.getString("type"),
        rs.getBigDecimal("amount"),
        rs.getBigDecimal("fee"),
        rs.getString("counterparty"),
        rs.getString("memo"),
        rs.getString("status"),
        rs.getString("reference"),
        JdbcTimes.instant(rs, "created_at"));
  }
}
