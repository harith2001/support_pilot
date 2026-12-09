# Eval Postgres start failed

- Time: 2026-12-09T17:01:00+05:30
- Prompt: The user asked for the result of the core-system start against the eval database.
- Outcome: blocked
- Files: none
- Work:
  - Read the start log. The command set DB_URL to localhost port 5433.
  - Liquibase still failed password authentication for user supportpilot.
- Notes: Day 6 tests stay on Testcontainers.
