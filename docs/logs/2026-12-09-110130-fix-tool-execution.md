# Fix tool execution defects

- Time: 2026-12-09T11:01:30+05:30
- Prompt: Fix two security defects. Disable provider tool execution. Make the stub read only the latest message.
- Outcome: done
- Files: agent-service/src/main/java/com/supportpilot/agent/model/ChatModelConfig.java, agent-service/src/main/java/com/supportpilot/agent/model/StubChatModel.java, agent-service/src/test/java/com/supportpilot/agent/model/ProviderToolExecutionTest.java, agent-service/src/test/java/com/supportpilot/agent/StubChatModelTest.java, agent-service/src/test/java/com/supportpilot/agent/ChatTransactionsSseTest.java
- Work:
  - Set OpenAI and Anthropic internal tool execution to false.
  - The stub now answers from the latest message only.
  - Ran the agent-service tests. 29 tests passed.
- Notes: none
