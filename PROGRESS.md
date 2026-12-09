# Day 7 progress

- Time: 2026-12-09T21:24:13+05:30
- Slice: D7-01 through D7-09 and D7-11. D7-10 was already done.

## Decisions

- The web app is React, TypeScript, and Vite. It has no component library.
- The browser calls the agent through the web server. The page does not add CORS.
- The five personas are fixed in the page. The login is a demo.
- The page keeps the token in memory. A reload clears the token.
- The page escapes HTML before it formats Markdown.
- A citation opens the knowledge file and scrolls to the section heading.
- The server sends `tool_call` with `name` and `status` only. The page shows one short line.
- The trace panel uses the latest `traceId` from `GET /api/traces/{conversationId}`. It hides tool text.
- A second chat for the same conversation waits until the first turn ends. The server sends SSE error `TURN_OPEN`.
- A successful confirm or reject reloads the trace panel.
- Compose publishes postgres on 5432 and the agent on 8080. `POSTGRES_PORT` and `AGENT_PORT` change only the host ports.
- The demo record is `docs/demo-script.md`. This repository has no video file.
- The README copies the eval report `eval/reports/20261209-181003.md`. The judge was skipped. The cost is 0.

## Files

- `web/` is the new chat UI.
- `docker-compose.yml` starts web, agent-service, core-system, mcp-server, and postgres.
- `core-system/Dockerfile`, `mcp-server/Dockerfile`, `agent-service/Dockerfile`, and `web/Dockerfile` build the images.
- `agent-service` chat code sends `tool_call`, maps timeout and rate-limit errors, and holds one open turn per conversation.
- `README.md` and `docs/demo-script.md` are new.
- `.env.example` and `.gitignore` list the host ports and the web build output.

## Left

- Definition of done tasks DOD-01 through DOD-09 are still TODO.
- Stretch tasks are still TODO.
- A turn that runs longer than 120 seconds closes the stream. The page shows the timeout banner. The server can still save the answer after the stream closes. A new send in that window receives `TURN_OPEN`.
- The images were rebuilt after the turn lock. Demo login for Nimal reached the chat page.
- This machine cannot publish host port 5432 or host port 8080. The local `.env` uses `POSTGRES_PORT=5433` and `AGENT_PORT=18080`.

## Gotchas

- Windows PostgreSQL 18 already listens on host port 5432.
- `httpd.exe` already listens on host port 8080.
- Windows excludes host port 8085.
- The image build must use `-Dmaven.test.skip=true`. `-DskipTests` still compiles the agent tests, and those tests need the mcp-server module.
- The first agent start downloads the embedding model `all-MiniLM-L6-v2`. The container needs network for that download.
- The `done` event trace id is the HTTP trace id. It is not `agent.trace_steps.trace_id`.
