# Fix two security defects

- Time: 2026-12-09T12:26:13+05:30
- Prompt: Fix the empty-search refusal and the reindex transaction. Require X-API-Key on the reindex path. Run the agent-service tests.
- Outcome: done
- Files: agent-service ChatService, KbSearchSession, KbIngestionService, KbReindexController, ApiException, EmptySearchForcesUnknownTest, KbReindexTest, KbIngestionTest
- Work:
  - ChatService replaces the assistant text with I don't know when a search ran and the hit list is empty. It stores that text and emits no citation.
  - rebuild deletes and inserts rag.kb_chunks in one transaction.
  - POST /api/admin/kb/reindex compares X-API-Key with core.api-key by SHA-256 and MessageDigest.isEqual. A missing or wrong key returns 401.
  - .\mvnw.cmd -pl agent-service -am test exited 0. 52 tests, 0 failures.
- Notes: KbReindexTest sets inheritProfiles false so the test profile key test-core-key wins over the dev profile.
