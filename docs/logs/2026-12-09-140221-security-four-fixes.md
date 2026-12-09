# Security four fixes

- Time: 2026-12-09T14:02:21+05:30
- Prompt: Fix the four security defects in the approval output check, the blocked user message, the confirm audit order, and the single-SIM result.
- Outcome: done
- Files: ToolLoop.java, ApprovalService.java, MessageRepository.java, GuardrailAuditTest.java, ApprovalDecisionTest.java
- Work:
  - The output check now runs on the approval preamble and on the confirm and reject assistant text.
  - A blocked user row is deleted before the refusal returns. The next prompt does not contain that text.
  - Confirm writes the audit row before the model call. Later tool calls after a high-risk stop are stored as BLOCKED.
  - A SIM list that is not exactly one SIM stays APPROVED and audits ERROR. The block endpoint is not called.
  - mvnw -pl agent-service -am test exited 0. Agent-service ran 79 tests.
- Notes: none
