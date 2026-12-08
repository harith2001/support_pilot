-- This file copies the DDL from SupportPilot_Project_Spec.md sections 7.2, 7.3, and 7.4.
-- The file has no seed data.
-- Section 7.5 describes the seed in prose and gives no INSERT statements.
-- Task D1-04 loads that seed.
-- A later change must not add a table, a column, an index, or an INSERT to this file unless the spec changes.

-- Core schema (section 7.2)
CREATE SCHEMA IF NOT EXISTS core;

CREATE TABLE core.customers (
  id            VARCHAR(16) PRIMARY KEY,              -- e.g. C-1001
  full_name     TEXT        NOT NULL,
  phone_number  VARCHAR(20) UNIQUE NOT NULL,
  kyc_tier      SMALLINT    NOT NULL DEFAULT 1,       -- 1..3
  status        VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE core.accounts (
  id            UUID PRIMARY KEY,
  customer_id   VARCHAR(16) NOT NULL REFERENCES core.customers(id),
  currency      CHAR(3)     NOT NULL DEFAULT 'LKR',
  balance       NUMERIC(14,2) NOT NULL,
  daily_limit   NUMERIC(14,2) NOT NULL,
  status        VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
);

CREATE TABLE core.sims (
  id            UUID PRIMARY KEY,
  customer_id   VARCHAR(16) NOT NULL REFERENCES core.customers(id),
  msisdn        VARCHAR(20) UNIQUE NOT NULL,
  status        VARCHAR(16) NOT NULL DEFAULT 'ACTIVE', -- ACTIVE | BLOCKED
  blocked_at    TIMESTAMPTZ,
  block_reason  TEXT
);

CREATE TABLE core.transactions (
  id            UUID PRIMARY KEY,
  account_id    UUID NOT NULL REFERENCES core.accounts(id),
  type          VARCHAR(20) NOT NULL,   -- TRANSFER_OUT|TRANSFER_IN|BILL_PAY|TOPUP|FEE|REFUND
  amount        NUMERIC(14,2) NOT NULL,
  fee           NUMERIC(14,2) NOT NULL DEFAULT 0,
  counterparty  TEXT,
  memo          TEXT,                   -- user-controlled text: an injection vector, test it
  status        VARCHAR(16) NOT NULL,   -- COMPLETED|FAILED|PENDING|REVERSED|DISPUTED
  reference     VARCHAR(40) NOT NULL,
  created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_tx_account_created ON core.transactions(account_id, created_at DESC);

CREATE TABLE core.tickets (
  id              VARCHAR(16) PRIMARY KEY,           -- e.g. T-2041
  customer_id     VARCHAR(16) NOT NULL REFERENCES core.customers(id),
  transaction_id  UUID REFERENCES core.transactions(id),
  category        VARCHAR(20) NOT NULL,              -- DISPUTE|SIM|FRAUD|GENERAL|ESCALATION
  priority        VARCHAR(8)  NOT NULL DEFAULT 'NORMAL',
  summary         TEXT NOT NULL,
  status          VARCHAR(16) NOT NULL DEFAULT 'OPEN',
  created_by      VARCHAR(16) NOT NULL,              -- AGENT|CUSTOMER|STAFF
  idempotency_key VARCHAR(64) UNIQUE,
  created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE core.fee_rules (
  id          SERIAL PRIMARY KEY,
  tx_type     VARCHAR(20) NOT NULL,
  kyc_tier    SMALLINT NOT NULL,
  min_amount  NUMERIC(14,2) NOT NULL,
  max_amount  NUMERIC(14,2) NOT NULL,
  flat_fee    NUMERIC(14,2) NOT NULL DEFAULT 0,
  percent_fee NUMERIC(5,2)  NOT NULL DEFAULT 0
);

-- Agent schema (section 7.3)
CREATE SCHEMA IF NOT EXISTS agent;

CREATE TABLE agent.conversations (
  id           UUID PRIMARY KEY,
  customer_id  VARCHAR(16) NOT NULL,
  created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE agent.messages (
  id               BIGSERIAL PRIMARY KEY,
  conversation_id  UUID NOT NULL REFERENCES agent.conversations(id),
  role             VARCHAR(12) NOT NULL,   -- USER|ASSISTANT|TOOL
  content          TEXT,
  tool_calls_json  JSONB,                  -- assistant tool calls
  tool_call_id     VARCHAR(64),            -- for TOOL role
  created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE agent.approvals (
  id               UUID PRIMARY KEY,
  conversation_id  UUID NOT NULL REFERENCES agent.conversations(id),
  customer_id      VARCHAR(16) NOT NULL,
  tool_name        VARCHAR(64) NOT NULL,
  tool_call_id     VARCHAR(64) NOT NULL,
  args_json        JSONB NOT NULL,
  args_hash        CHAR(64) NOT NULL,      -- SHA-256 of canonical args
  summary          TEXT NOT NULL,          -- human-readable description shown in UI
  status           VARCHAR(12) NOT NULL DEFAULT 'PENDING', -- PENDING|APPROVED|REJECTED|EXPIRED|EXECUTED
  expires_at       TIMESTAMPTZ NOT NULL,
  decided_at       TIMESTAMPTZ,
  created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE agent.trace_steps (
  id               BIGSERIAL PRIMARY KEY,
  trace_id         UUID NOT NULL,          -- one per user turn
  conversation_id  UUID NOT NULL,
  step_index       INT  NOT NULL,
  step_type        VARCHAR(16) NOT NULL,   -- LLM_CALL|TOOL_CALL|RETRIEVAL|GUARDRAIL|APPROVAL
  name             VARCHAR(80) NOT NULL,
  input_summary    TEXT,                   -- redacted
  output_summary   TEXT,                   -- redacted
  latency_ms       INT,
  prompt_tokens    INT,
  completion_tokens INT,
  cost_usd         NUMERIC(10,6),
  status           VARCHAR(12) NOT NULL,   -- OK|ERROR|BLOCKED
  created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE agent.audit_log (
  id               BIGSERIAL PRIMARY KEY,
  conversation_id  UUID NOT NULL,
  customer_id      VARCHAR(16) NOT NULL,
  action           VARCHAR(64) NOT NULL,   -- e.g. BLOCK_SIM, RAISE_DISPUTE
  args_json        JSONB NOT NULL,
  approval_id      UUID,
  result           VARCHAR(16) NOT NULL,
  created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- RAG schema (section 7.4)
CREATE EXTENSION IF NOT EXISTS vector;
CREATE SCHEMA IF NOT EXISTS rag;

CREATE TABLE rag.kb_chunks (
  id         UUID PRIMARY KEY,
  content    TEXT NOT NULL,
  metadata   JSONB NOT NULL,              -- doc_id, title, section, version, source_file
  embedding  VECTOR(384)                  -- 384 for MiniLM; adjust if you change the model
);
CREATE INDEX ix_kb_chunks_embedding
  ON rag.kb_chunks USING hnsw (embedding vector_cosine_ops);
