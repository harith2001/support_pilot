# DevOps compose rebuild

- Time: 2026-12-09T20:21:35+05:30
- Prompt: Rebuild and start the compose stack after the Dockerfiles skip tests. Check host ports and the login page. Do not edit files.
- Outcome: blocked
- Files: docs/logs/2026-12-09-202135-devops-compose-rebuild.md
- Work:
  - docker compose up -d --build built web, core-system, mcp-server, and agent-service.
  - The agent container stayed Created. Docker refused host port 8085.
  - Port 8085 is a Windows TCP exclusion. The listener is System pid 4.
  - Ports 8081, 8082, and 5433 accepted a connection. Port 3000 did not.
  - The fetch of http://localhost:3000 failed. Demo login was not confirmed.
- Notes: No product files were changed. Windows PostgreSQL and httpd.exe were left running. No secrets were recorded.
