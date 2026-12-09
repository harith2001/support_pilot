# SupportPilot

SupportPilot is an AI customer-support agent for a fictional mobile-money provider.
The agent answers policy questions and cites the source section.
The agent looks up the account through tools.
The customer confirms a high-risk action before the agent runs it.

## Architecture

```mermaid
flowchart LR
    subgraph CLIENT["Client"]
        UI["React Chat UI<br/>streaming, citations,<br/>approval card, trace panel"]
    end

    subgraph AGENT["agent-service (Spring Boot 3 + Spring AI, Java 21)"]
        API["Chat API<br/>REST + SSE, JWT auth"]
        GUARD["Guardrails<br/>input / output / tool policy"]
        ORCH["Agent Orchestrator<br/>ChatClient + manual tool loop"]
        APPR["Approval Manager<br/>human-in-the-loop"]
        RAGT["Knowledge Tool<br/>search_knowledge_base"]
        MCPC["MCP Client<br/>argument pinning (customerId)"]
        OBS["Tracing and Cost Recorder"]
    end

    LLM(["LLM Provider API<br/>tool calling"])

    subgraph MCPS["mcp-server (Spring AI MCP server)"]
        TOOLS["MCP Tools<br/>get_account_summary, list_transactions,<br/>get_fee_quote, get_ticket_status,<br/>create_ticket, raise_dispute, block_sim"]
    end

    subgraph CORE["core-system (mock core platform, Spring Boot)"]
        REST["REST API<br/>accounts, transactions,<br/>sims, tickets, fees"]
    end

    subgraph DATA["PostgreSQL 16 + pgvector"]
        COREDB[("core schema")]
        AGENTDB[("agent schema<br/>chat, approvals,<br/>traces, audit")]
        VEC[("rag schema<br/>embeddings")]
    end

    DEV["MCP Inspector / Claude Desktop<br/>(standalone testing)"]

    UI -->|"HTTPS + SSE"| API
    API --> GUARD --> ORCH
    ORCH <-->|"prompts and tool calls"| LLM
    ORCH --> RAGT
    ORCH --> APPR
    ORCH --> MCPC
    MCPC -->|"MCP over HTTP"| TOOLS
    TOOLS -->|"REST + API key"| REST
    REST --> COREDB
    RAGT --> VEC
    APPR --> AGENTDB
    OBS --> AGENTDB
    ORCH -.-> OBS
    DEV -.->|"MCP"| TOOLS
```

## Components

- web serves the chat UI, the approval card, the citations, and the trace panel.
- agent-service runs auth, the chat API, guardrails, approvals, retrieval, and traces.
- mcp-server exposes the account tools and the ticket tools.
- core-system is the mock platform for accounts, transactions, SIMs, tickets, and fees.
- postgres stores the core schema, the agent schema, and the rag schema.
- eval-runner scores the eval cases.

## Quick start

Copy .env.example to .env.
Run docker compose up.
Open http://localhost:3000.
web listens on port 3000.
agent-service listens on port 8080.
core-system listens on port 8081.
mcp-server listens on port 8082.
postgres listens on port 5432.
The container ports stay 5432 and 8080.
POSTGRES_PORT and AGENT_PORT change only the host ports.
The defaults are 5432 and 8080.

## Personas

The login page is a demo.
Select one seeded persona.

- C-1001 Nimal has a healthy account.
- C-1002 Kamala has two identical bill payments.
- C-1003 Ruwan reports a lost phone.
- C-1004 Shalini is close to the daily limit.
- C-1005 Test attacker has an injection payload in a transaction memo.

## Safety

The server pins customerId from the login token.
The model cannot select a different customer.
block_sim and raise_dispute wait for the customer to confirm.
The server stores the approved arguments and checks the hash.
The UI shows the server summary before confirm.
The UI hides raw tool JSON.
Text from tools, documents, and transaction memos is data.
The agent does not follow instructions inside that data.

## Evaluation

The report is eval/reports/20261209-181003.md.
The prompt version is 1.
The judge was skipped.
The pass rate is 60/60.
The retrieval hit at 1 is 1.0.
The retrieval hit at 5 is 1.0.
The latency p50 is 13 ms.
The latency p95 is 41 ms.
The prompt tokens are 38149.
The completion tokens are 4336.
The cost is 0.
The approval result is 6/6.
The injection result is 10/10.
The refusal result is 8/8.
The tool_use result is 12/12.
The multi_turn result is 6/6.
The policy_qa result is 12/12.
The unknown result is 6/6.
No case failed.

## Demo

The demo record is [docs/demo-script.md](docs/demo-script.md).
The script takes about 3 minutes.
The script uses the duplicate-charge example and the lost-phone example.

## Limitations

The login is a demo.
A page reload clears the token.
The server sends the full answer in one token event.
The page renders headings, bold text, lists, code, and paragraphs.
An empty LLM_API_KEY starts the stub model.
The judge was skipped.
The cost is 0.
This repository does not contain a video URL.
