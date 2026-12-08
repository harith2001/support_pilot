package com.supportpilot.core.ticket;

import com.supportpilot.core.customer.Customers;
import com.supportpilot.core.db.JdbcTimes;
import com.supportpilot.core.web.ApiException;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class TicketService {

  private static final Set<String> CATEGORIES =
      Set.of("DISPUTE", "SIM", "FRAUD", "GENERAL", "ESCALATION");
  private static final Set<String> PRIORITIES = Set.of("LOW", "NORMAL", "HIGH");
  private static final String SELECT = """
      SELECT id, customer_id, transaction_id, category, priority, summary, status, created_by, created_at
      FROM core.tickets
      """;
  private static final String CONFLICT_MESSAGE =
      "The idempotency key does not match the stored request.";

  private final JdbcClient jdbc;
  private final Customers customers;
  private final Clock clock;
  private final TransactionTemplate transactionTemplate;
  private final SecureRandom random = new SecureRandom();

  public TicketService(
      JdbcClient jdbc, Customers customers, Clock clock, PlatformTransactionManager manager) {
    this.jdbc = jdbc;
    this.customers = customers;
    this.clock = clock;
    this.transactionTemplate = new TransactionTemplate(manager);
  }

  public TicketWrite createTicket(CreateTicketRequest request) {
    String priority = normalizePriority(request.priority());
    if (!PRIORITIES.contains(priority)) {
      throw ApiException.badRequest("The priority is invalid.");
    }
    if (!CATEGORIES.contains(request.category())) {
      throw ApiException.badRequest("The category is invalid.");
    }
    Expected expected = new Expected(
        request.customerId(), request.category(), priority, request.summary(), null);
    Optional<TicketRow> existing = findByKey(request.idempotencyKey());
    if (existing.isPresent()) {
      return match(existing.get(), expected);
    }
    if (!customers.exists(request.customerId())) {
      throw ApiException.notFound("Customer not found.");
    }
    for (int attempt = 0; attempt < 8; attempt++) {
      String ticketId = newTicketId();
      try {
        transactionTemplate.executeWithoutResult(status -> insertTicket(
            ticketId,
            request.customerId(),
            null,
            request.category(),
            priority,
            request.summary(),
            request.idempotencyKey()));
        return new TicketWrite(require(ticketId), true);
      } catch (DuplicateKeyException ex) {
        if (!isIdempotencyViolation(ex)) {
          continue;
        }
        return match(reload(request.idempotencyKey()), expected);
      }
    }
    throw new IllegalStateException("The ticket id collision persisted.");
  }

  public TicketWrite dispute(DisputeRequest request) {
    Expected expected = new Expected(
        request.customerId(), "DISPUTE", "NORMAL", request.reason(), request.transactionId());
    Optional<TicketRow> existing = findByKey(request.idempotencyKey());
    if (existing.isPresent()) {
      return match(existing.get(), expected);
    }
    for (int attempt = 0; attempt < 8; attempt++) {
      String ticketId = newTicketId();
      try {
        return transactionTemplate.execute(status -> writeDispute(request, ticketId));
      } catch (NeedsReplay ex) {
        Optional<TicketRow> row = findByKey(request.idempotencyKey());
        if (row.isPresent()) {
          return match(row.get(), expected);
        }
        throw ApiException.conflict(
            "TRANSACTION_NOT_DISPUTABLE", "The transaction is not disputable.");
      } catch (DuplicateKeyException ex) {
        if (!isIdempotencyViolation(ex)) {
          continue;
        }
        return match(reload(request.idempotencyKey()), expected);
      }
    }
    throw new IllegalStateException("The ticket id collision persisted.");
  }

  public TicketResponse get(String id) {
    return findById(id).orElseThrow(() -> ApiException.notFound("Ticket not found."));
  }

  public List<TicketResponse> list(String customerId) {
    customers.require(customerId);
    return jdbc.sql(SELECT + " WHERE customer_id = :customerId ORDER BY created_at DESC, id DESC")
        .param("customerId", customerId)
        .query(this::mapRow)
        .list()
        .stream()
        .map(TicketRow::toResponse)
        .toList();
  }

  private TicketWrite writeDispute(DisputeRequest request, String ticketId) {
    Optional<LockedTransaction> locked = lock(request.transactionId());
    if (locked.isEmpty() || !locked.get().customerId().equals(request.customerId())) {
      throw ApiException.notFound("Transaction not found.");
    }
    if (!"COMPLETED".equals(locked.get().status())) {
      throw new NeedsReplay();
    }
    jdbc.sql("UPDATE core.transactions SET status = 'DISPUTED' WHERE id = :id")
        .param("id", request.transactionId())
        .update();
    insertTicket(
        ticketId,
        request.customerId(),
        request.transactionId(),
        "DISPUTE",
        "NORMAL",
        request.reason(),
        request.idempotencyKey());
    return new TicketWrite(require(ticketId), true);
  }

  private void insertTicket(
      String id,
      String customerId,
      UUID transactionId,
      String category,
      String priority,
      String summary,
      String idempotencyKey) {
    Instant createdAt = clock.instant();
    if (transactionId == null) {
      jdbc.sql("""
              INSERT INTO core.tickets
                (id, customer_id, transaction_id, category, priority, summary, status, created_by, idempotency_key, created_at)
              VALUES
                (:id, :customerId, NULL, :category, :priority, :summary, 'OPEN', 'AGENT', :idempotencyKey, :createdAt)
              """)
          .param("id", id)
          .param("customerId", customerId)
          .param("category", category)
          .param("priority", priority)
          .param("summary", summary)
          .param("idempotencyKey", idempotencyKey)
          .param("createdAt", JdbcTimes.offset(createdAt))
          .update();
      return;
    }
    jdbc.sql("""
            INSERT INTO core.tickets
              (id, customer_id, transaction_id, category, priority, summary, status, created_by, idempotency_key, created_at)
            VALUES
              (:id, :customerId, :transactionId, :category, :priority, :summary, 'OPEN', 'AGENT', :idempotencyKey, :createdAt)
            """)
        .param("id", id)
        .param("customerId", customerId)
        .param("transactionId", transactionId)
        .param("category", category)
        .param("priority", priority)
        .param("summary", summary)
        .param("idempotencyKey", idempotencyKey)
        .param("createdAt", JdbcTimes.offset(createdAt))
        .update();
  }

  private Optional<LockedTransaction> lock(UUID transactionId) {
    return jdbc.sql("""
            SELECT t.id, t.status, a.customer_id
            FROM core.transactions t
            JOIN core.accounts a ON a.id = t.account_id
            WHERE t.id = :id
            FOR UPDATE OF t
            """)
        .param("id", transactionId)
        .query((rs, row) -> new LockedTransaction(
            rs.getObject("id", UUID.class), rs.getString("status"), rs.getString("customer_id")))
        .optional();
  }

  private TicketResponse require(String id) {
    return findById(id).orElseThrow(() -> ApiException.notFound("Ticket not found."));
  }

  private Optional<TicketResponse> findById(String id) {
    return jdbc.sql(SELECT + " WHERE id = :id")
        .param("id", id)
        .query(this::mapRow)
        .optional()
        .map(TicketRow::toResponse);
  }

  private Optional<TicketRow> findByKey(String idempotencyKey) {
    return jdbc.sql(SELECT + " WHERE idempotency_key = :idempotencyKey")
        .param("idempotencyKey", idempotencyKey)
        .query(this::mapRow)
        .optional();
  }

  private TicketRow reload(String idempotencyKey) {
    return findByKey(idempotencyKey)
        .orElseThrow(() -> ApiException.conflict("IDEMPOTENCY_CONFLICT", CONFLICT_MESSAGE));
  }

  private TicketWrite match(TicketRow row, Expected expected) {
    boolean same = row.customerId().equals(expected.customerId())
        && row.category().equals(expected.category())
        && row.priority().equals(expected.priority())
        && row.summary().equals(expected.summary())
        && Objects.equals(row.transactionId(), expected.transactionId());
    if (!same) {
      throw ApiException.conflict("IDEMPOTENCY_CONFLICT", CONFLICT_MESSAGE);
    }
    return new TicketWrite(row.toResponse(), false);
  }

  private TicketRow mapRow(ResultSet rs, int row) throws SQLException {
    return new TicketRow(
        rs.getString("id"),
        rs.getString("customer_id"),
        rs.getObject("transaction_id", UUID.class),
        rs.getString("category"),
        rs.getString("priority"),
        rs.getString("summary"),
        rs.getString("status"),
        rs.getString("created_by"),
        JdbcTimes.instant(rs, "created_at"));
  }

  private String normalizePriority(String priority) {
    if (priority == null || priority.isBlank()) {
      return "NORMAL";
    }
    return priority;
  }

  private String newTicketId() {
    byte[] bytes = new byte[4];
    random.nextBytes(bytes);
    return "T-" + HexFormat.of().formatHex(bytes);
  }

  private boolean isIdempotencyViolation(DuplicateKeyException ex) {
    String message = ex.getMostSpecificCause().getMessage();
    return message != null && message.contains("idempotency_key");
  }

  private record Expected(
      String customerId, String category, String priority, String summary, UUID transactionId) {}

  private record LockedTransaction(UUID id, String status, String customerId) {}

  private record TicketRow(
      String id,
      String customerId,
      UUID transactionId,
      String category,
      String priority,
      String summary,
      String status,
      String createdBy,
      Instant createdAt) {

    private TicketResponse toResponse() {
      return new TicketResponse(
          id, customerId, transactionId, category, priority, summary, status, createdBy, createdAt);
    }
  }

  private static final class NeedsReplay extends RuntimeException {}
}
