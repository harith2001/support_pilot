package com.supportpilot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import com.supportpilot.core.sim.BlockSimRequest;
import com.supportpilot.core.sim.SimResponse;
import com.supportpilot.core.sim.SimService;
import com.supportpilot.core.web.ApiException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class BlockIdempotencyRaceIntegrationTest extends DevIntegrationTest {

  private static final UUID SIM_C1001 =
      UUID.fromString("22222222-2222-2222-2222-222222222001");
  private static final UUID SIM_C1003 =
      UUID.fromString("22222222-2222-2222-2222-222222222003");

  @Autowired
  private SimService simService;

  @BeforeEach
  void resetSeed() {
    seedService.reset();
  }

  @Test
  void oneKeyBlocksOnlyOneOfTwoSims() throws Exception {
    String key = "race-block-key";
    String reason = "Lost phone";
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      Future<Object> first = pool.submit(() -> call(start, SIM_C1001, "C-1001", reason, key));
      Future<Object> second = pool.submit(() -> call(start, SIM_C1003, "C-1003", reason, key));
      start.countDown();
      Object left = first.get(30, TimeUnit.SECONDS);
      Object right = second.get(30, TimeUnit.SECONDS);
      int successes = 0;
      int conflicts = 0;
      for (Object result : List.of(left, right)) {
        if (result instanceof SimResponse sim) {
          assertEquals("BLOCKED", sim.status());
          successes++;
        } else if (result instanceof ApiException ex) {
          assertEquals("IDEMPOTENCY_CONFLICT", ex.error());
          conflicts++;
        } else {
          fail("Unexpected block result");
        }
      }
      assertEquals(1, successes);
      assertEquals(1, conflicts);
      assertEquals(1, blockedSimCount());
    } finally {
      pool.shutdownNow();
    }
  }

  private Object call(
      CountDownLatch start, UUID simId, String customerId, String reason, String key)
      throws Exception {
    start.await();
    try {
      return simService.block(simId, new BlockSimRequest(customerId, reason, key));
    } catch (ApiException ex) {
      return ex;
    }
  }

  private int blockedSimCount() {
    return jdbc.sql("""
            SELECT COUNT(*)
            FROM core.sims
            WHERE status = 'BLOCKED'
              AND (id = :sim1 OR id = :sim3)
            """)
        .param("sim1", SIM_C1001)
        .param("sim3", SIM_C1003)
        .query((rs, row) -> rs.getInt(1))
        .single();
  }
}
