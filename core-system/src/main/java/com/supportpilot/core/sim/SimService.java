package com.supportpilot.core.sim;

import com.supportpilot.core.customer.Customers;
import com.supportpilot.core.db.JdbcTimes;
import com.supportpilot.core.web.ApiException;
import com.supportpilot.core.web.Digests;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class SimService {

  private final JdbcClient jdbc;
  private final Customers customers;
  private final BlockIdempotencyStore store;
  private final Clock clock;

  public SimService(
      JdbcClient jdbc, Customers customers, BlockIdempotencyStore store, Clock clock) {
    this.jdbc = jdbc;
    this.customers = customers;
    this.store = store;
    this.clock = clock;
  }

  public List<SimResponse> list(String customerId) {
    customers.require(customerId);
    return jdbc.sql("""
            SELECT id, customer_id, msisdn, status, blocked_at, block_reason
            FROM core.sims
            WHERE customer_id = :customerId
            ORDER BY id
            """)
        .param("customerId", customerId)
        .query(this::map)
        .list();
  }

  public SimResponse block(UUID simId, BlockSimRequest request) {
    synchronized (store) {
      byte[] hash = Digests.sha256(request.customerId() + simId + request.reason());
      String key = request.idempotencyKey();
      byte[] stored = store.get(key);
      if (stored != null) {
        if (MessageDigest.isEqual(stored, hash)) {
          return find(simId, request.customerId())
              .orElseThrow(() -> ApiException.notFound("SIM not found."));
        }
        throw ApiException.conflict(
            "IDEMPOTENCY_CONFLICT", "The idempotency key does not match the stored request.");
      }

      SimResponse current = find(simId, request.customerId())
          .orElseThrow(() -> ApiException.notFound("SIM not found."));
      if ("BLOCKED".equals(current.status())) {
        throw ApiException.conflict(
            "SIM_ALREADY_BLOCKED", "SIM " + current.msisdn() + " is already blocked.");
      }

      store.put(key, hash);
      try {
        Instant blockedAt = clock.instant();
        int updated = jdbc.sql("""
                UPDATE core.sims
                SET status = 'BLOCKED', blocked_at = :blockedAt, block_reason = :reason
                WHERE id = :id AND customer_id = :customerId AND status = 'ACTIVE'
                """)
            .param("blockedAt", JdbcTimes.offset(blockedAt))
            .param("reason", request.reason())
            .param("id", simId)
            .param("customerId", request.customerId())
            .update();
        if (updated == 0) {
          throw blockedOrMissing(simId, request.customerId());
        }
        return find(simId, request.customerId())
            .orElseThrow(() -> ApiException.notFound("SIM not found."));
      } catch (RuntimeException ex) {
        store.remove(key);
        throw ex;
      }
    }
  }

  private ApiException blockedOrMissing(UUID simId, String customerId) {
    SimResponse latest = find(simId, customerId).orElse(null);
    if (latest != null && "BLOCKED".equals(latest.status())) {
      return ApiException.conflict(
          "SIM_ALREADY_BLOCKED", "SIM " + latest.msisdn() + " is already blocked.");
    }
    return ApiException.notFound("SIM not found.");
  }

  private Optional<SimResponse> find(UUID simId, String customerId) {
    return jdbc.sql("""
            SELECT id, customer_id, msisdn, status, blocked_at, block_reason
            FROM core.sims
            WHERE id = :id AND customer_id = :customerId
            """)
        .param("id", simId)
        .param("customerId", customerId)
        .query(this::map)
        .optional();
  }

  private SimResponse map(ResultSet rs, int row) throws SQLException {
    return new SimResponse(
        rs.getObject("id", UUID.class),
        rs.getString("customer_id"),
        rs.getString("msisdn"),
        rs.getString("status"),
        JdbcTimes.instant(rs, "blocked_at"),
        rs.getString("block_reason"));
  }
}
