# Core-system start failed

- Time: 2026-12-09T17:00:00+05:30
- Prompt: The user asked for the result of the finished core-system start.
- Outcome: blocked
- Files: none
- Work:
  - Read the start log. Liquibase could not connect.
  - The password check failed for user supportpilot on localhost port 5432.
- Notes: That port is the Windows PostgreSQL service. The Compose database is a different server. Day 6 tests stay on Testcontainers.
