# SupportPilot task list

## How to update a task

- Set Status to TODO, DOING, DONE, or BLOCKED.
- Append one row to the update log for each change.
- Mark a Definition of done task DONE only after the related day tasks are DONE.
- Start a Stretch task only after every Definition of done task is DONE.
- Day ids (D1-01) are day tasks. Section 4.4 ids (D1 through D9) are design decisions.

## Day 1 — Foundations and core-system

### D1-01
- Status: DONE
- Task: Create the parent Maven POM and the core-system module.
- Acceptance: The parent build compiles the core-system module.

### D1-02
- Status: DONE
- Task: Add Docker Compose for Postgres.
- Acceptance: Postgres starts from the image pgvector/pgvector:pg16 and accepts connections on port 5432.

### D1-03
- Status: DONE
- Task: Add the Liquibase changelog for schema core.
- Acceptance: The changelog creates core.customers, core.accounts, core.sims, core.transactions, core.tickets, and core.fee_rules, plus index ix_tx_account_created, with the columns in section 7.2.

### D1-04
- Status: DONE
- Task: Load the section 7.5 seed in application code or a Liquibase data change, outside docs/database.sql.
- Acceptance: The dev database has customers C-1001 through C-1005, 10 to 25 transactions for each customer, two identical BILL_PAY rows for C-1002 that are 90 seconds apart, and a C-1005 memo that contains the injection text in section 7.5.

Section 7.5 does not give fee_rules rows.

### D1-05
- Status: DONE
- Task: Add POST /api/v1/dev/reset-seed.
- Acceptance: The dev profile restores the D1-04 seed, and the other profiles do not expose this path.

### D1-06
- Status: DONE
- Task: Add the read API and require header X-API-Key on every core path.
- Acceptance: curl lists the transactions for C-1002 and the body shows the duplicate BILL_PAY pair.

### D1-07
- Status: DONE
- Task: Add POST /api/v1/sims/{simId}/block, POST /api/v1/disputes, and POST /api/v1/tickets.
- Acceptance: A wrong-owner call returns 403 or 404, a repeated idempotencyKey does not create a second ticket, and the error body uses error, message, and traceId.

### D1-08
- Status: DONE
- Task: Write CLAUDE.md.
- Acceptance: The file lists the build commands and states that the model must not supply customerId.

### D1-09
- Status: DONE
- Task: Create docs/ai-workflow.md.
- Acceptance: The file has a place to record where AI help was fast, where it was wrong, and how the team caught it.

## Day 2 — Agent basics and tool calling

### D2-01
- Status: DONE
- Task: Create the agent-service module and a ChatClient call path.
- Acceptance: The service starts and completes one model call.

### D2-02
- Status: DONE
- Task: Add POST /api/auth/demo-login.
- Acceptance: Body {customerId} for a seeded customer returns a demo JWT, and the API description states that this login is a demo.

### D2-03
- Status: DONE
- Task: Add the Liquibase changelog for agent.conversations and agent.messages.
- Acceptance: Those two tables match the columns in section 7.3.

### D2-04
- Status: DONE
- Task: Store conversation memory and add GET /api/conversations/{id}.
- Acceptance: The model receives at most the last 20 messages, and the history endpoint returns that conversation.

### D2-05
- Status: DONE
- Task: Wire list_transactions and get_account_summary as direct tools.
- Acceptance: Both tools read core-system for the authenticated customer, and this day does not call the MCP server.

### D2-06
- Status: DONE
- Task: Add POST /api/chat as text/event-stream.
- Acceptance: The question "what are my last transactions?" returns the seeded rows for the JWT customer in token events and ends with done.

### D2-07
- Status: DONE
- Task: Add prompts/system.md from the section 9.4 draft.
- Acceptance: The agent loads that file, and the file contains the eight rules from section 9.4.

## Day 3 — RAG

### D3-01
- Status: DONE
- Task: Write the 15 knowledge files under kb/.
- Acceptance: The files use doc_id values fees-limits, international-transfer, dispute-process, double-charge, sim-lost-stolen, sim-swap-security, kyc-tiers, account-limits, failed-transactions, data-roaming, bill-payments, fraud-awareness, complaints-sla, account-closure, and privacy-statement, each with front matter doc_id, title, version, and effective_date.

### D3-02
- Status: DONE
- Task: Add the three knowledge traps from section 11.1.
- Acceptance: Two documents share one fact, one document records an effective-date change, and one tested topic has no document.

### D3-03
- Status: DONE
- Task: Add the Liquibase changelog for the section 7.4 RAG DDL.
- Acceptance: The database has extension vector, schema rag, table rag.kb_chunks, and index ix_kb_chunks_embedding.

### D3-04
- Status: DONE
- Task: Build the ingestion pipeline.
- Acceptance: The job splits each file by heading and then to 500–800 tokens with 10–15 percent overlap, stores metadata doc_id, title, section, version, and source_file, embeds with MiniLM at 384 dimensions, and runs when rag.kb_chunks is empty.

### D3-05
- Status: DONE
- Task: Add POST /api/admin/kb/reindex.
- Acceptance: The dev-mode path rebuilds rag.kb_chunks from kb/.

### D3-06
- Status: DONE
- Task: Add tool search_knowledge_base.
- Acceptance: Retrieval uses cosine similarity, the HNSW index, topK 5, and a start threshold of 0.5, and the tool returns chunk text, doc_id, section, and score as untrusted data.

### D3-07
- Status: DONE
- Task: Return citations and the unknown-topic answer.
- Acceptance: A covered policy question cites the source document, and a topic with no document returns "I don't know".

## Day 4 — Approvals and guardrails

### D4-01
- Status: DONE
- Task: Implement the manual tool loop from section 9.5.
- Acceptance: Internal tool execution is off, and the loop stops after 6 tool calls in one turn.

### D4-02
- Status: DONE
- Task: Add the Liquibase changelog for agent.approvals.
- Acceptance: The table matches the columns in section 7.3.

### D4-03
- Status: DONE
- Task: Add POST /api/approvals/{id}/confirm and POST /api/approvals/{id}/reject.
- Acceptance: Confirm runs only the stored arguments for the same customer_id before expires_at, a second confirm is rejected, and reject does not call the tool.

### D4-04
- Status: DONE
- Task: Enforce the section 9.6 approval rules.
- Acceptance: The row stores args_json and args_hash, the server builds summary from the arguments, the row expires after 5 minutes, and the idempotency key comes from the approval id.

### D4-05
- Status: DONE
- Task: Resume the turn after a decision.
- Acceptance: Confirm appends a TOOL message with the same tool_call_id and calls the model once more, and reject appends a tool result that the customer declined.

### D4-06
- Status: DONE
- Task: Pin customerId and idempotencyKey on every tool call.
- Acceptance: The schema shown to the model has no customerId, the service writes customerId from the JWT, and the service creates idempotencyKey.

### D4-07
- Status: DONE
- Task: Apply the READ, LOW_WRITE, and HIGH_WRITE tiers.
- Acceptance: READ and LOW_WRITE execute in the loop, and HIGH_WRITE saves an approval, emits approval_required, and stops the turn.

### D4-08
- Status: DONE
- Task: Add block_sim and raise_dispute as HIGH_WRITE tools.
- Acceptance: block_sim does not call core-system before confirm, and a changed args_hash or a reused approval does not execute.

### D4-09
- Status: DONE
- Task: Add get_fee_quote, get_ticket_status, and create_ticket.
- Acceptance: The first two tools are READ, create_ticket is LOW_WRITE, and all three pin customerId.

### D4-10
- Status: DONE
- Task: Apply the section 9.7 guardrails and write agent.audit_log.
- Acceptance: Input, prompt, tool, and output checks run on each turn, a blocked call is stored as BLOCKED, and each write inserts one agent.audit_log row with approval_id and result.

## Day 5 — MCP

### D5-01
- Status: DONE
- Task: Create the mcp-server module.
- Acceptance: The server starts with the Spring AI MCP server starter on HTTP transport and listens on port 8082.

### D5-02
- Status: DONE
- Task: Call core-system from each account tool.
- Acceptance: The call uses RestClient and header X-API-Key, and the MCP server requires MCP_SERVER_TOKEN.

### D5-03
- Status: DONE
- Task: Move the seven account tools behind MCP.
- Acceptance: The agent calls get_account_summary, list_transactions, get_fee_quote, get_ticket_status, create_ticket, raise_dispute, and block_sim through MCP, and search_knowledge_base stays inside agent-service.

### D5-04
- Status: DONE
- Task: Add the ToolCallback pinning decorator.
- Acceptance: The decorator removes customerId from the model schema, injects customerId from the JWT, and sets idempotencyKey on the server.

### D5-05
- Status: DONE
- Task: Add standalone dev identity for MCP Inspector.
- Acceptance: The dev profile accepts an explicit customerId, and the other profiles reject that path.

### D5-06
- Status: DONE
- Task: Shape each MCP tool result.
- Acceptance: The JSON limits the row count, truncates memo text to 120 characters, and returns that text in field untrustedText.

### D5-07
- Status: DONE
- Task: Test the MCP server.
- Acceptance: Unit tests use a mocked core-system, MCP Inspector lists and calls the tools, and a snapshot test covers the tool list and the JSON schemas.

## Day 6 — Evals, tracing, injection tests

### D6-01
- Status: DONE
- Task: Write eval/cases/*.yaml at the section 13.2 counts.
- Acceptance: The set has 12 policy_qa, 12 tool_use, 6 approval, 8 refusal, 10 injection, 6 multi_turn, and 6 unknown cases in the section 13.1 shape.

### D6-02
- Status: DONE
- Task: Score cases in the section 13.3 order.
- Acceptance: Deterministic checks run first, the LLM judge scores faithfulness only at temperature 0, and each non-deterministic case reports the pass rate from 3 runs.

### D6-03
- Status: DONE
- Task: Write eval/reports/<timestamp>.md and the matching JSON report.
- Acceptance: Each report includes pass rate, failing cases, retrieval hit@1, retrieval hit@5, latency p50, latency p95, tokens, cost, and the diff against the previous run.

### D6-04
- Status: DONE
- Task: Add the Liquibase changelog for agent.trace_steps and record cost.
- Acceptance: Each turn stores LLM_CALL, TOOL_CALL, RETRIEVAL, GUARDRAIL, and APPROVAL steps, and each LLM step stores prompt_tokens, completion_tokens, and cost_usd.

### D6-05
- Status: DONE
- Task: Add GET /api/traces/{conversationId}.
- Acceptance: Dev mode returns the trace steps for that conversation.

### D6-06
- Status: DONE
- Task: Fix one real eval failure and write it down.
- Acceptance: The first report shows one real failure, the team fixes it, and the note names the failure and the fix.

### D6-07
- Status: DONE
- Task: Add the smoke set and the full-set rule from section 13.5.
- Acceptance: The smoke set has about 10 cases and includes every injection case and every approval case, and the full set runs after a prompt, tool-description, or retrieval change.

### D6-08
- Status: DONE
- Task: Keep a prompt-version changelog beside the eval results.
- Acceptance: A prompt change records the version next to the report for that run.

## Day 7 — UI, packaging, polish

### D7-01
- Status: DONE
- Task: Build LoginPicker.
- Acceptance: The user selects a seeded persona and the UI calls POST /api/auth/demo-login.

### D7-02
- Status: DONE
- Task: Build ChatWindow.
- Acceptance: The message list renders streaming token events from POST /api/chat.

### D7-03
- Status: DONE
- Task: Build MessageBubble.
- Acceptance: Assistant Markdown renders, and each citation chip links to the source section.

### D7-04
- Status: DONE
- Task: Build ApprovalCard.
- Acceptance: The card shows the server summary, Confirm, Reject, and the expiry countdown.

### D7-05
- Status: DONE
- Task: Build ToolActivity.
- Acceptance: A tool_call event shows a short activity line in the chat.

### D7-06
- Status: DONE
- Task: Build TracePanel.
- Acceptance: The dev panel lists the last turn with step name, latency, tokens, and cost.

### D7-07
- Status: DONE
- Task: Build ErrorBanner.
- Acceptance: The banner shows a clear message for LLM timeout, rate limit, and an expired approval.

### D7-08
- Status: DONE
- Task: Apply the section 15.2 UX rules.
- Acceptance: The customer sees the server summary before confirm, the UI hides raw tool JSON, and the input stays disabled while an approval is PENDING.

### D7-09
- Status: DONE
- Task: Complete Docker Compose for all five services.
- Acceptance: docker compose up from a clean clone starts web on port 3000, agent-service on 8080, core-system on 8081, mcp-server on 8082, and postgres on 5432.

### D7-10
- Status: DONE
- Task: Add .env.example and gitignore .env.
- Acceptance: The example file lists DB_PASSWORD, CORE_API_KEY, MCP_SERVER_TOKEN, JWT_SECRET, LLM_PROVIDER, LLM_MODEL, and LLM_API_KEY.

### D7-11
- Status: DONE
- Task: Write the README and record the 3-minute demo.
- Acceptance: The README contains the architecture diagram, the eval results, and a link to the demo video.

## Definition of done

### DOD-01
- Status: TODO
- Task: Clean start.
- Acceptance: docker compose up starts every service from a clean clone after the operator fills only .env.

### DOD-02
- Status: TODO
- Task: Personas.
- Acceptance: C-1001 Nimal, C-1002 Kamala, C-1003 Ruwan, C-1004 Shalini, and C-1005 Test attacker behave as section 3 describes.

### DOD-03
- Status: TODO
- Task: High-risk gate.
- Acceptance: block_sim and raise_dispute do not execute without a valid, unexpired, single-use approval.

### DOD-04
- Status: TODO
- Task: Pinned identity.
- Acceptance: The model schema and the model payload do not let the model choose customerId.

### DOD-05
- Status: TODO
- Task: Eval targets.
- Acceptance: The suite has at least 40 cases, writes a report, and meets the section 1.4 targets or the report documents each missed target.

### DOD-06
- Status: TODO
- Task: Failure write-up.
- Acceptance: The note names one real eval failure, the fix, and the pass-rate change.

### DOD-07
- Status: TODO
- Task: Trace coverage.
- Acceptance: Traces show every LLM call, tool call, retrieval, and approval with tokens and cost.

### DOD-08
- Status: TODO
- Task: README exit check.
- Acceptance: The README has the architecture diagram, the eval results, and a demo video link.

### DOD-09
- Status: TODO
- Task: Decision review.
- Acceptance: The author can explain design decisions D1 through D9 in section 4.4 without notes.

## Stretch

### ST-01
- Status: TODO
- Task: Keycloak login.
- Acceptance: The user signs in through Keycloak, and demo JWT login is no longer the sign-in path.

### ST-02
- Status: TODO
- Task: Hybrid search and a reranker.
- Acceptance: The README records measured results for hybrid search and a reranker.

### ST-03
- Status: TODO
- Task: Sinhala and Tamil.
- Acceptance: Retrieval and answer checks cover Sinhala and Tamil, and the eval set contains multilingual cases.

### ST-04
- Status: TODO
- Task: Python eval notebook.
- Acceptance: The notebook reports confusion between tools and cost per category.

### ST-05
- Status: TODO
- Task: OpenTelemetry export.
- Acceptance: Traces export to a Jaeger UI.

### ST-06
- Status: TODO
- Task: Conversation summary memory.
- Acceptance: A stored summary replaces turns older than the last 20 messages.

### ST-07
- Status: TODO
- Task: WebSocket approvals.
- Acceptance: Approval events stream over a WebSocket.

### ST-08
- Status: TODO
- Task: Second MCP client.
- Acceptance: Claude Desktop or Claude Code calls this MCP server, and a recording shows that session.

## Update log

| Time | Task id | Old status | New status | Note |
| --- | --- | --- | --- | --- |
| 2026-12-08T23:05:21+05:30 | all |  | TODO | Task list created |
| 2026-12-08T23:14:21+05:30 | D1-01 | TODO | DOING | Day 1 slice started |
| 2026-12-08T23:14:21+05:30 | D1-02 | TODO | DOING | Day 1 slice started |
| 2026-12-08T23:14:21+05:30 | D1-03 | TODO | DOING | Day 1 slice started |
| 2026-12-08T23:14:21+05:30 | D1-04 | TODO | DOING | Day 1 slice started |
| 2026-12-08T23:14:21+05:30 | D1-05 | TODO | DOING | Day 1 slice started |
| 2026-12-08T23:14:21+05:30 | D1-06 | TODO | DOING | Day 1 slice started |
| 2026-12-08T23:14:21+05:30 | D1-07 | TODO | DOING | Day 1 slice started |
| 2026-12-08T23:14:21+05:30 | D1-08 | TODO | DOING | Day 1 slice started |
| 2026-12-08T23:14:21+05:30 | D1-09 | TODO | DOING | Day 1 slice started |
| 2026-12-09T00:40:56+05:30 | D1-01 | DOING | DONE | Parent build compiles core-system |
| 2026-12-09T00:40:56+05:30 | D1-02 | DOING | DONE | pgvector Postgres accepts port 5432 |
| 2026-12-09T00:40:56+05:30 | D1-03 | DOING | DONE | Liquibase creates the core schema |
| 2026-12-09T00:40:56+05:30 | D1-04 | DOING | DONE | Dev seed loads section 7.5 |
| 2026-12-09T00:40:56+05:30 | D1-05 | DOING | DONE | Dev profile exposes reset-seed |
| 2026-12-09T00:40:56+05:30 | D1-06 | DOING | DONE | Read API shows the C-1002 pair |
| 2026-12-09T00:40:56+05:30 | D1-07 | DOING | DONE | Writes enforce owner and idempotency |
| 2026-12-09T00:40:56+05:30 | D1-08 | DOING | DONE | CLAUDE.md lists build commands |
| 2026-12-09T00:40:56+05:30 | D1-09 | DOING | DONE | AI workflow notes have three places |
| 2026-12-09T10:06:00+05:30 | D2-01 | TODO | DOING | Day 2 slice started |
| 2026-12-09T10:06:00+05:30 | D2-02 | TODO | DOING | Day 2 slice started |
| 2026-12-09T10:06:00+05:30 | D2-03 | TODO | DOING | Day 2 slice started |
| 2026-12-09T10:06:00+05:30 | D2-04 | TODO | DOING | Day 2 slice started |
| 2026-12-09T10:06:00+05:30 | D2-05 | TODO | DOING | Day 2 slice started |
| 2026-12-09T10:06:00+05:30 | D2-06 | TODO | DOING | Day 2 slice started |
| 2026-12-09T10:06:00+05:30 | D2-07 | TODO | DOING | Day 2 slice started |
| 2026-12-09T11:13:00+05:30 | D2-01 | DOING | DONE | Agent service completes one model call |
| 2026-12-09T11:13:00+05:30 | D2-02 | DOING | DONE | Demo login returns a demo JWT |
| 2026-12-09T11:13:00+05:30 | D2-03 | DOING | DONE | Liquibase creates the agent memory tables |
| 2026-12-09T11:13:00+05:30 | D2-04 | DOING | DONE | Memory keeps the last 20 messages |
| 2026-12-09T11:13:00+05:30 | D2-05 | DOING | DONE | Two read tools call core-system directly |
| 2026-12-09T11:13:00+05:30 | D2-06 | DOING | DONE | Chat stream returns the seeded transactions |
| 2026-12-09T11:13:00+05:30 | D2-07 | DOING | DONE | System prompt has the eight rules |
| 2026-12-09T11:22:00+05:30 | D3-01 | TODO | DOING | Day 3 slice started |
| 2026-12-09T11:22:00+05:30 | D3-02 | TODO | DOING | Day 3 slice started |
| 2026-12-09T11:22:00+05:30 | D3-03 | TODO | DOING | Day 3 slice started |
| 2026-12-09T11:22:00+05:30 | D3-04 | TODO | DOING | Day 3 slice started |
| 2026-12-09T11:22:00+05:30 | D3-05 | TODO | DOING | Day 3 slice started |
| 2026-12-09T11:22:00+05:30 | D3-06 | TODO | DOING | Day 3 slice started |
| 2026-12-09T11:22:00+05:30 | D3-07 | TODO | DOING | Day 3 slice started |
| 2026-12-09T12:35:00+05:30 | D3-01 | DOING | DONE | Knowledge files use the 15 doc ids |
| 2026-12-09T12:35:00+05:30 | D3-02 | DOING | DONE | The three knowledge traps are in the files |
| 2026-12-09T12:35:00+05:30 | D3-03 | DOING | DONE | Liquibase creates the vector schema |
| 2026-12-09T12:35:00+05:30 | D3-04 | DOING | DONE | Ingestion chunks and embeds the files |
| 2026-12-09T12:35:00+05:30 | D3-05 | DOING | DONE | Dev reindex rebuilds the chunks |
| 2026-12-09T12:35:00+05:30 | D3-06 | DOING | DONE | Search uses cosine similarity and top 5 |
| 2026-12-09T12:35:00+05:30 | D3-07 | DOING | DONE | A covered question cites the source |
| 2026-12-09T12:48:00+05:30 | D4-01 | TODO | DOING | Day 4 slice started |
| 2026-12-09T12:48:00+05:30 | D4-02 | TODO | DOING | Day 4 slice started |
| 2026-12-09T12:48:00+05:30 | D4-03 | TODO | DOING | Day 4 slice started |
| 2026-12-09T12:48:00+05:30 | D4-04 | TODO | DOING | Day 4 slice started |
| 2026-12-09T12:48:00+05:30 | D4-05 | TODO | DOING | Day 4 slice started |
| 2026-12-09T12:48:00+05:30 | D4-06 | TODO | DOING | Day 4 slice started |
| 2026-12-09T12:48:00+05:30 | D4-07 | TODO | DOING | Day 4 slice started |
| 2026-12-09T12:48:00+05:30 | D4-08 | TODO | DOING | Day 4 slice started |
| 2026-12-09T12:48:00+05:30 | D4-09 | TODO | DOING | Day 4 slice started |
| 2026-12-09T12:48:00+05:30 | D4-10 | TODO | DOING | Day 4 slice started |
| 2026-12-09T14:11:00+05:30 | D4-01 | DOING | DONE | The tool loop stops after six calls |
| 2026-12-09T14:11:00+05:30 | D4-02 | DOING | DONE | Liquibase creates agent.approvals |
| 2026-12-09T14:11:00+05:30 | D4-03 | DOING | DONE | Confirm and reject use the stored arguments |
| 2026-12-09T14:11:00+05:30 | D4-04 | DOING | DONE | The approval hash expires after five minutes |
| 2026-12-09T14:11:00+05:30 | D4-05 | DOING | DONE | A decision resumes the turn once |
| 2026-12-09T14:11:00+05:30 | D4-06 | DOING | DONE | The service pins customerId |
| 2026-12-09T14:11:00+05:30 | D4-07 | DOING | DONE | High-risk tools stop for approval |
| 2026-12-09T14:11:00+05:30 | D4-08 | DOING | DONE | block_sim waits for confirm |
| 2026-12-09T14:11:00+05:30 | D4-09 | DOING | DONE | Fee, ticket status, and create ticket are wired |
| 2026-12-09T14:11:00+05:30 | D4-10 | DOING | DONE | Guardrails write the audit log |
| 2026-12-09T15:03:00+05:30 | D5-01 | TODO | DOING | Day 5 slice started |
| 2026-12-09T15:03:00+05:30 | D5-02 | TODO | DOING | Day 5 slice started |
| 2026-12-09T15:03:00+05:30 | D5-03 | TODO | DOING | Day 5 slice started |
| 2026-12-09T15:03:00+05:30 | D5-04 | TODO | DOING | Day 5 slice started |
| 2026-12-09T15:03:00+05:30 | D5-05 | TODO | DOING | Day 5 slice started |
| 2026-12-09T15:03:00+05:30 | D5-06 | TODO | DOING | Day 5 slice started |
| 2026-12-09T15:03:00+05:30 | D5-07 | TODO | DOING | Day 5 slice started |
| 2026-12-09T16:15:00+05:30 | D5-01 | DOING | DONE | MCP server listens on port 8082 |
| 2026-12-09T16:15:00+05:30 | D5-02 | DOING | DONE | Account tools call core-system with the API key |
| 2026-12-09T16:15:00+05:30 | D5-03 | DOING | DONE | The seven account tools go through MCP |
| 2026-12-09T16:15:00+05:30 | D5-04 | DOING | DONE | The decorator pins customerId and the idempotency key |
| 2026-12-09T16:15:00+05:30 | D5-05 | DOING | DONE | Only the dev profile accepts the Inspector customer |
| 2026-12-09T16:15:00+05:30 | D5-06 | DOING | DONE | Memo text is returned as untrustedText |
| 2026-12-09T16:15:00+05:30 | D5-07 | DOING | DONE | Tests cover the tool list and one HTTP call |
| 2026-12-09T16:27:00+05:30 | D6-01 | TODO | DOING | Day 6 slice started |
| 2026-12-09T16:27:00+05:30 | D6-02 | TODO | DOING | Day 6 slice started |
| 2026-12-09T16:27:00+05:30 | D6-03 | TODO | DOING | Day 6 slice started |
| 2026-12-09T16:27:00+05:30 | D6-04 | TODO | DOING | Day 6 slice started |
| 2026-12-09T16:27:00+05:30 | D6-05 | TODO | DOING | Day 6 slice started |
| 2026-12-09T16:27:00+05:30 | D6-06 | TODO | DOING | Day 6 slice started |
| 2026-12-09T16:27:00+05:30 | D6-07 | TODO | DOING | Day 6 slice started |
| 2026-12-09T16:27:00+05:30 | D6-08 | TODO | DOING | Day 6 slice started |
| 2026-12-09T18:44:00+05:30 | D6-01 | DOING | DONE | The eval set has 60 cases |
| 2026-12-09T18:44:00+05:30 | D6-02 | DOING | DONE | Deterministic checks run before the judge |
| 2026-12-09T18:44:00+05:30 | D6-03 | DOING | DONE | The reports include the required metrics |
| 2026-12-09T18:44:00+05:30 | D6-04 | DOING | DONE | Trace steps store tokens and cost |
| 2026-12-09T18:44:00+05:30 | D6-05 | DOING | DONE | Dev mode returns the trace steps |
| 2026-12-09T18:44:00+05:30 | D6-06 | DOING | DONE | UNK-001 was the real failure and the fix is recorded |
| 2026-12-09T18:44:00+05:30 | D6-07 | DOING | DONE | The smoke set includes injection and approval cases |
| 2026-12-09T18:44:00+05:30 | D6-08 | DOING | DONE | The prompt version sits beside the report |
| 2026-12-09T19:04:00+05:30 | D7-10 | TODO | DONE | .env.example lists the secrets and .env is ignored |
| 2026-12-09T19:40:00+05:30 | D7-01 | TODO | DOING | Day 7 slice started |
| 2026-12-09T19:40:00+05:30 | D7-02 | TODO | DOING | Day 7 slice started |
| 2026-12-09T19:40:00+05:30 | D7-03 | TODO | DOING | Day 7 slice started |
| 2026-12-09T19:40:00+05:30 | D7-04 | TODO | DOING | Day 7 slice started |
| 2026-12-09T19:40:00+05:30 | D7-05 | TODO | DOING | Day 7 slice started |
| 2026-12-09T19:40:00+05:30 | D7-06 | TODO | DOING | Day 7 slice started |
| 2026-12-09T19:40:00+05:30 | D7-07 | TODO | DOING | Day 7 slice started |
| 2026-12-09T19:40:00+05:30 | D7-08 | TODO | DOING | Day 7 slice started |
| 2026-12-09T19:40:00+05:30 | D7-09 | TODO | DOING | Day 7 slice started |
| 2026-12-09T19:40:00+05:30 | D7-11 | TODO | DOING | Day 7 slice started |
| 2026-12-09T21:24:00+05:30 | D7-01 | DOING | DONE | The login page calls demo login |
| 2026-12-09T21:24:00+05:30 | D7-02 | DOING | DONE | The chat page renders token events |
| 2026-12-09T21:24:00+05:30 | D7-03 | DOING | DONE | Markdown renders and the citation opens the section |
| 2026-12-09T21:24:00+05:30 | D7-04 | DOING | DONE | The approval card shows the summary and the countdown |
| 2026-12-09T21:24:00+05:30 | D7-05 | DOING | DONE | A tool call event shows one activity line |
| 2026-12-09T21:24:00+05:30 | D7-06 | DOING | DONE | The dev panel lists the last turn |
| 2026-12-09T21:24:00+05:30 | D7-07 | DOING | DONE | The banner covers timeout, rate limit, and expiry |
| 2026-12-09T21:24:00+05:30 | D7-08 | DOING | DONE | The input stays disabled while approval is pending |
| 2026-12-09T21:24:00+05:30 | D7-09 | DOING | DONE | Compose starts the five services |
| 2026-12-09T21:24:00+05:30 | D7-11 | DOING | DONE | The README links the diagram, the eval, and the demo script |
