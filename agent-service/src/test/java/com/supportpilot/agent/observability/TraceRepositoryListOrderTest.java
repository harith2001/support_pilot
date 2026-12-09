package com.supportpilot.agent.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TraceRepositoryListOrderTest {

  @Test
  void listOrdersByCreatedAtThenStepIndexThenId() {
    assertEquals("ORDER BY created_at, step_index, id", TraceRepository.LIST_ORDER);
  }
}
