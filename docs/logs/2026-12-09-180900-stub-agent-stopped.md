# Stub agent process stopped

- Time: 2026-12-09T18:09:00+05:30
- Prompt: The user asked for the result of the stub agent start after the jar install.
- Outcome: done
- Files: none
- Work:
  - Read the start log. Tomcat listened on port 8090.
  - The process served the eval requests, then Maven reported exit code -1.
- Notes: The stop happened after the eval report. The process is not still running.
