# Block idempotency lock

- Time: 2026-12-09T00:22:35+05:30
- Prompt: Fix the block idempotency race. One lock must cover the block decision, the database update, and SeedService reset clear.
- Outcome: done
- Files: core-system/src/main/java/com/supportpilot/core/sim/SimService.java, core-system/src/main/java/com/supportpilot/core/sim/BlockIdempotencyStore.java, core-system/src/test/java/com/supportpilot/core/BlockIdempotencyRaceIntegrationTest.java
- Work:
  - SimService.block now synchronizes on the BlockIdempotencyStore for the whole decision and the database update.
  - BlockIdempotencyStore.clear uses that same lock.
  - A stored key is removed when the SIM is missing or already blocked.
  - Ran BlockIdempotencyRaceIntegrationTest. The test passed. Failures: 0. Errors: 0.
- Notes: Docker was already running. The full suite was not run.
