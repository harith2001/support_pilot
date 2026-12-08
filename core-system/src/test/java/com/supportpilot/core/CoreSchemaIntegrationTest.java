package com.supportpilot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CoreSchemaIntegrationTest extends DevIntegrationTest {

  @BeforeEach
  void resetSeed() {
    seedService.reset();
  }

  @Test
  void coreSchemaMatchesSection72() {
    assertEquals(
        List.of("accounts", "customers", "fee_rules", "sims", "tickets", "transactions"),
        tables());
    assertEquals(
        List.of("id", "full_name", "phone_number", "kyc_tier", "status", "created_at"),
        columns("customers"));
    assertEquals(
        List.of("id", "customer_id", "currency", "balance", "daily_limit", "status"),
        columns("accounts"));
    assertEquals(
        List.of("id", "customer_id", "msisdn", "status", "blocked_at", "block_reason"),
        columns("sims"));
    assertEquals(
        List.of(
            "id",
            "account_id",
            "type",
            "amount",
            "fee",
            "counterparty",
            "memo",
            "status",
            "reference",
            "created_at"),
        columns("transactions"));
    assertEquals(
        List.of(
            "id",
            "customer_id",
            "transaction_id",
            "category",
            "priority",
            "summary",
            "status",
            "created_by",
            "idempotency_key",
            "created_at"),
        columns("tickets"));
    assertEquals(
        List.of("id", "tx_type", "kyc_tier", "min_amount", "max_amount", "flat_fee", "percent_fee"),
        columns("fee_rules"));
    assertEquals(1, count("""
        SELECT COUNT(*)
        FROM pg_indexes
        WHERE schemaname = 'core' AND indexname = 'ix_tx_account_created'
        """));
    assertTrue(names("""
        SELECT schema_name
        FROM information_schema.schemata
        WHERE schema_name IN ('agent', 'rag')
        """).isEmpty());
    assertEquals(0, count("SELECT COUNT(*) FROM core.fee_rules"));
    assertEquals(
        List.of("C-1001", "C-1002", "C-1003", "C-1004", "C-1005"),
        names("SELECT id FROM core.customers ORDER BY id"));
    assertEquals(
        List.of(12, 12, 12, 12, 12),
        counts("""
            SELECT COUNT(t.id)
            FROM core.customers c
            JOIN core.accounts a ON a.customer_id = c.id
            JOIN core.transactions t ON t.account_id = a.id
            GROUP BY c.id
            ORDER BY c.id
            """));
  }

  private List<String> tables() {
    return names("""
        SELECT table_name
        FROM information_schema.tables
        WHERE table_schema = 'core' AND table_type = 'BASE TABLE'
        ORDER BY table_name
        """);
  }

  private List<String> columns(String table) {
    return jdbc.sql("""
            SELECT column_name
            FROM information_schema.columns
            WHERE table_schema = 'core' AND table_name = :table
            ORDER BY ordinal_position
            """)
        .param("table", table)
        .query((rs, row) -> rs.getString(1))
        .list();
  }

  private List<String> names(String sql) {
    return jdbc.sql(sql).query((rs, row) -> rs.getString(1)).list();
  }

  private List<Integer> counts(String sql) {
    return jdbc.sql(sql).query((rs, row) -> rs.getInt(1)).list();
  }

  private int count(String sql) {
    return jdbc.sql(sql).query((rs, row) -> rs.getInt(1)).single();
  }
}
