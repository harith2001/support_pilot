package com.supportpilot.agent.tool;

import com.supportpilot.agent.memory.MessageRepository;
import com.supportpilot.agent.memory.TurnContext;
import java.util.ArrayDeque;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.lang.Nullable;

public class PersistingToolCallback implements ToolCallback {

  private static final Logger log = LoggerFactory.getLogger(PersistingToolCallback.class);
  private static final ThreadLocal<ArrayDeque<String>> IDS = ThreadLocal.withInitial(ArrayDeque::new);

  private final ToolCallback delegate;
  private final MessageRepository messages;

  public PersistingToolCallback(ToolCallback delegate, MessageRepository messages) {
    this.delegate = delegate;
    this.messages = messages;
  }

  public static void pushIds(List<String> ids) {
    IDS.get().addAll(ids);
  }

  public static void clearIds() {
    IDS.remove();
  }

  @Override
  public ToolDefinition getToolDefinition() {
    return delegate.getToolDefinition();
  }

  @Override
  public ToolMetadata getToolMetadata() {
    return delegate.getToolMetadata();
  }

  @Override
  public String call(String toolInput) {
    return call(toolInput, null);
  }

  @Override
  public String call(String toolInput, @Nullable ToolContext toolContext) {
    String result = toolContext == null ? delegate.call(toolInput) : delegate.call(toolInput, toolContext);
    if (!TurnContext.isEmpty()) {
      String toolCallId = pollId();
      if (toolCallId == null) {
        toolCallId = idFrom(toolContext);
      }
      messages.insertTool(TurnContext.conversationId(), result, toolCallId);
      log.info("Tool {} finished.", delegate.getToolDefinition().name());
    }
    return result;
  }

  private static String pollId() {
    return IDS.get().pollFirst();
  }

  private String idFrom(@Nullable ToolContext toolContext) {
    if (toolContext == null || toolContext.getToolCallHistory() == null) {
      return null;
    }
    String name = delegate.getToolDefinition().name();
    List<Message> history = toolContext.getToolCallHistory();
    for (int index = history.size() - 1; index >= 0; index--) {
      if (history.get(index) instanceof AssistantMessage assistant && assistant.hasToolCalls()) {
        for (AssistantMessage.ToolCall call : assistant.getToolCalls()) {
          if (name.equals(call.name())) {
            return call.id();
          }
        }
      }
    }
    return null;
  }
}
