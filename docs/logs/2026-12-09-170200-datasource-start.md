# Datasource env start failed

- Time: 2026-12-09T17:02:00+05:30
- Prompt: The user asked for the result of the core-system start that set the datasource environment.
- Outcome: blocked
- Files: none
- Work:
  - Read the start log. The URL was jdbc:postgresql://localhost:5433/supportpilot.
  - Liquibase failed password authentication for user supportpilot.
- Notes: Day 6 tests stay on Testcontainers.
