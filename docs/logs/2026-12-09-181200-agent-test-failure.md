# Eval and agent test failure

- Time: 2026-12-09T18:12:00+05:30
- Prompt: The user asked for the result of the eval-runner and agent-service test run.
- Outcome: partial
- Files: none
- Work:
  - Read the Surefire summary. mcp-server ran 18 tests with 0 failures.
  - agent-service ran 86 tests with 1 failure.
  - KbReindexTest.reindexWithoutJwtRebuildsTheSameCount expected status 200 and received 401.
- Notes: The Day 6 implementation still owns the fix.
