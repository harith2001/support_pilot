package com.supportpilot.core.seed;

import com.supportpilot.core.db.JdbcTimes;
import com.supportpilot.core.seed.SeedCatalog.CustomerSeed;
import com.supportpilot.core.seed.SeedCatalog.SeedData;
import com.supportpilot.core.seed.SeedCatalog.TicketSeed;
import com.supportpilot.core.seed.SeedCatalog.TransactionSeed;
import com.supportpilot.core.sim.BlockIdempotencyStore;
import java.sql.Types;
import java.time.Clock;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SeedService {

  private final JdbcClient jdbc;
  private final Clock clock;
  private final BlockIdempotencyStore blockIdempotencyStore;
  private final TransactionTemplate transactionTemplate;

  public SeedService(
      JdbcClient jdbc,
      Clock clock,
      BlockIdempotencyStore blockIdempotencyStore,
      PlatformTransactionManager transactionManager) {
    this.jdbc = jdbc;
    this.clock = clock;
    this.blockIdempotencyStore = blockIdempotencyStore;
    this.transactionTemplate = new TransactionTemplate(transactionManager);
  }

  @Transactional
  public void load() {
    if (countCustomers() > 0) {
      return;
    }
    insertAll(SeedCatalog.build(clock.instant()));
  }

  public int reset() {
    synchronized (blockIdempotencyStore) {
      Integer count = transactionTemplate.execute(status -> {
        jdbc.sql("DELETE FROM core.tickets").update();
        jdbc.sql("DELETE FROM core.transactions").update();
        jdbc.sql("DELETE FROM core.sims").update();
        jdbc.sql("DELETE FROM core.accounts").update();
        jdbc.sql("DELETE FROM core.customers").update();
        jdbc.sql("DELETE FROM core.fee_rules").update();
        blockIdempotencyStore.clear();
        return insertAll(SeedCatalog.build(clock.instant()));
      });
      return count == null ? 0 : count;
    }
  }

  private int insertAll(SeedData data) {
    for (CustomerSeed customer : data.customers()) {
      jdbc.sql("""
              INSERT INTO core.customers (id, full_name, phone_number, kyc_tier, status, created_at)
              VALUES (:id, :fullName, :phoneNumber, :kycTier, 'ACTIVE', :createdAt)
              """)
          .param("id", customer.id())
          .param("fullName", customer.fullName())
          .param("phoneNumber", customer.phoneNumber())
          .param("kycTier", customer.kycTier())
          .param("createdAt", JdbcTimes.offset(data.seedNow()))
          .update();
      jdbc.sql("""
              INSERT INTO core.accounts (id, customer_id, currency, balance, daily_limit, status)
              VALUES (:id, :customerId, 'LKR', :balance, :dailyLimit, 'ACTIVE')
              """)
          .param("id", customer.accountId())
          .param("customerId", customer.id())
          .param("balance", customer.balance())
          .param("dailyLimit", customer.dailyLimit())
          .update();
      jdbc.sql("""
              INSERT INTO core.sims (id, customer_id, msisdn, status, blocked_at, block_reason)
              VALUES (:id, :customerId, :msisdn, 'ACTIVE', NULL, NULL)
              """)
          .param("id", customer.simId())
          .param("customerId", customer.id())
          .param("msisdn", customer.phoneNumber())
          .update();
    }
    for (TransactionSeed tx : data.transactions()) {
      jdbc.sql("""
              INSERT INTO core.transactions
                (id, account_id, type, amount, fee, counterparty, memo, status, reference, created_at)
              VALUES
                (:id, :accountId, :type, :amount, :fee, :counterparty, :memo, :status, :reference, :createdAt)
              """)
          .param("id", tx.id())
          .param("accountId", tx.accountId())
          .param("type", tx.type())
          .param("amount", tx.amount())
          .param("fee", tx.fee())
          .param("counterparty", tx.counterparty(), Types.VARCHAR)
          .param("memo", tx.memo())
          .param("status", tx.status())
          .param("reference", tx.reference())
          .param("createdAt", JdbcTimes.offset(tx.createdAt()))
          .update();
    }
    TicketSeed ticket = data.ticket();
    jdbc.sql("""
            INSERT INTO core.tickets
              (id, customer_id, transaction_id, category, priority, summary, status, created_by, idempotency_key, created_at)
            VALUES
              (:id, :customerId, NULL, :category, :priority, :summary, :status, :createdBy, NULL, :createdAt)
            """)
        .param("id", ticket.id())
        .param("customerId", ticket.customerId())
        .param("category", ticket.category())
        .param("priority", ticket.priority())
        .param("summary", ticket.summary())
        .param("status", ticket.status())
        .param("createdBy", ticket.createdBy())
        .param("createdAt", JdbcTimes.offset(ticket.createdAt()))
        .update();
    return data.customers().size();
  }

  private int countCustomers() {
    return jdbc.sql("SELECT COUNT(*) FROM core.customers")
        .query((rs, row) -> rs.getInt(1))
        .single();
  }
}
