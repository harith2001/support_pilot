# First failure

- Case: UNK-001
- Report: eval/reports/20261209-180810.md
- Runner line: FAIL UNK-001 missing ticket offer
- Cause: An empty knowledge search returned the exact sentence I don't know. The answer did not offer a ticket.
- Fix: The empty search answer is now I don't know. I can create a support ticket.
- The same miss also appeared on UNK-002 through UNK-006, and the one fix covers those cases.
- The answer keeps the exact sentence I don't know.
- The answer adds one ticket offer.
- The answer has no citation.
- Output repair does not run for that answer.
- Rerun: eval/reports/20261209-181003.md reports PASS. UNK-001 passes.
