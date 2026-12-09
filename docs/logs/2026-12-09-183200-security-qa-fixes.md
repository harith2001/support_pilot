# Security and QA fixes

- Time: 2026-12-09T18:32:00+05:30
- Prompt: Fix five security defects and two QA failures. Do not change the UNK-001 answer.
- Outcome: done
- Files: HttpAgentClient, ToolLoop, ApprovalService, TraceRepository, CostCalculator, EvalMain, FaithfulnessJudge, first report, first-failure note
- Work:
  - A core-system tool result sets executedWithoutApproval.
  - Confirm writes TOOL_CALL. The pending step stays APPROVAL.
  - A judge error fails that case and the runner still writes the report.
  - Trace rows order by created_at, then step_index, then id.
  - An unknown model uses the default price. Stub cost stays 0.
  - The first report lists only UNK-001.
  - The test command exited 0.
- Notes: none
