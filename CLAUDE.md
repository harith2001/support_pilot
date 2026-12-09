# Core-system

Run `mvnw.cmd -DskipTests compile` on Windows.

Run `./mvnw -DskipTests compile` on Linux or macOS.

Run `mvnw.cmd test` on Windows.

Run `./mvnw test` on Linux or macOS.

Run `mvnw.cmd -pl core-system spring-boot:run` on Windows.

Run `./mvnw -pl core-system spring-boot:run` on Linux or macOS.

Add `-Dspring-boot.run.profiles=dev` when you start the dev profile.

Copy `.env.example` to `.env`.

The services read secrets from `.env` at startup.

`.env` is not committed.

The dev API key name is `CORE_API_KEY`.

Run `docker compose up -d postgres`.

The model must not supply customerId.

Core-system listens on port 8081.

The C-1002 account id is `11111111-1111-1111-1111-111111111002`.

# Agent-service

Run `mvnw.cmd -pl agent-service spring-boot:run` on Windows.

Run `./mvnw -pl agent-service spring-boot:run` on Linux or macOS.

Add `-Dspring-boot.run.profiles=dev` when you start the dev profile.

Set `JAVA_HOME` to `C:\Program Files\Java\jdk-23` before `mvnw.cmd` on this machine. The default `JAVA_HOME` is JDK 18 and cannot compile release 21.

Agent-service listens on port 8080.

The dev JWT secret name is `JWT_SECRET`.

Set `JWT_SECRET` in `.env`.

On this machine, host port 5432 is Windows PostgreSQL 18. Agent tests use Testcontainers. A manual run must set `DB_URL` to the Compose Postgres.

Run `curl -X POST http://localhost:8080/api/admin/kb/reindex` when the dev profile is active.

The confirm path is POST /api/approvals/{id}/confirm.
The reject path is POST /api/approvals/{id}/reject.
The idempotency key for a confirmed high-risk tool is the approval id.

# MCP server

Run `mvnw.cmd -pl mcp-server spring-boot:run` on Windows.
Add `-Dspring-boot.run.profiles=dev` when you start the dev profile.
MCP server listens on port 8082.
The token name is `MCP_SERVER_TOKEN`.
Set `MCP_SERVER_TOKEN` in `.env`.
MCP Inspector uses SSE at http://127.0.0.1:8082/sse.
Send header `Authorization: Bearer` plus the `MCP_SERVER_TOKEN` value from `.env`.
Send header `X-Customer-Id` with the customer id.
