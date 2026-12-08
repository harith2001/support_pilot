# Reset transaction order

- Time: 2026-12-09T00:32:56+05:30
- Prompt: Open the reset transaction only after SeedService holds the BlockIdempotencyStore monitor.
- Outcome: done
- Files: core-system/src/main/java/com/supportpilot/core/seed/SeedService.java
- Work:
  - Removed @Transactional from reset.
  - reset takes the monitor first. TransactionTemplate then runs the deletes, clear, and inserts.
  - load keeps @Transactional. SimService.block was not changed.
  - Ran BlockIdempotencyRaceIntegrationTest and DevResetSeedIntegrationTest. Both passed.
- Notes: Tests run: 2. Failures: 0. Errors: 0.
