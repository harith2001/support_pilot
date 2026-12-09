# Docker test compile skip

- Time: 2026-12-09T20:16:00+05:30
- Prompt: Skip test compilation in the three Docker Maven package commands.
- Outcome: done
- Files: agent-service/Dockerfile, core-system/Dockerfile, mcp-server/Dockerfile
- Work:
  - Replaced -DskipTests with -Dmaven.test.skip=true in each package command.
- Notes: Docker Compose and Maven were not run. Java was not edited.
