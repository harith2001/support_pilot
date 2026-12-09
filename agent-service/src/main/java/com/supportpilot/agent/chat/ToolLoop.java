package com.supportpilot.agent.chat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.supportpilot.agent.approval.ApprovalService;
import com.supportpilot.agent.audit.AuditRepository;
import com.supportpilot.agent.chat.ChatResult.ApprovalNotice;
import com.supportpilot.agent.guardrail.GuardrailService;
import com.supportpilot.agent.memory.MemoryWindow;
import com.supportpilot.agent.memory.MessageRepository;
import com.supportpilot.agent.memory.StoredMessage;
import com.supportpilot.agent.observability.CostCalculator;
import com.supportpilot.agent.observability.TraceRecorder;
import com.supportpilot.agent.prompt.SystemPrompt;
import com.supportpilot.agent.rag.KbSearchSession;
import com.supportpilot.agent.tool.AccountTools;
import com.supportpilot.agent.tool.CreateTicketQuery;
import com.supportpilot.agent.tool.FeeQuoteQuery;
import com.supportpilot.agent.tool.KnowledgeQuery;
import com.supportpilot.agent.tool.KnowledgeTools;
import com.supportpilot.agent.tool.ListTransactionsQuery;
import com.supportpilot.agent.tool.SupportTools;
import com.supportpilot.agent.tool.TicketStatusQuery;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage.ToolResponse;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.model.tool.DefaultToolCallingChatOptions;
import org.springframework.stereotype.Component;

@Component
public class ToolLoop {

  private static final int CAP = 6;
  private static final String BLOCKED = "{\"status\":\"BLOCKED\"}";
  private static final Set<String> CATEGORIES = Set.of("DISPUTE", "SIM", "FRAUD", "GENERAL", "ESCALATION");
  private static final Set<String> PRIORITIES = Set.of("LOW", "NORMAL", "HIGH");

  private final ChatClient chatClient;
  private final SystemPrompt systemPrompt;
  private final MessageRepository messages;
  private final MemoryWindow memoryWindow;
  private final GuardrailService guardrails;
  private final ApprovalService approvals;
  private final AuditRepository audits;
  private final AccountTools accountTools;
  private final KnowledgeTools knowledgeTools;
  private final SupportTools supportTools;
  private final ObjectMapper objectMapper;
  private final TraceRecorder traces;

  public ToolLoop(
      ChatClient chatClient,
      SystemPrompt systemPrompt,
      MessageRepository messages,
      MemoryWindow memoryWindow,
      GuardrailService guardrails,
      ApprovalService approvals,
      AuditRepository audits,
      AccountTools accountTools,
      KnowledgeTools knowledgeTools,
      SupportTools supportTools,
      ObjectMapper objectMapper,
      TraceRecorder traces) {
    this.chatClient = chatClient;
    this.systemPrompt = systemPrompt;
    this.messages = messages;
    this.memoryWindow = memoryWindow;
    this.guardrails = guardrails;
    this.approvals = approvals;
    this.audits = audits;
    this.accountTools = accountTools;
    this.knowledgeTools = knowledgeTools;
    this.supportTools = supportTools;
    this.objectMapper = objectMapper;
    this.traces = traces;
  }

  public ChatResult run(UUID conversationId, String customerId, String userMessage) {
    traces.begin(conversationId);
    guardrails.beginTurn();
    try {
      if (guardrails.blockInput(userMessage)) {
        messages.deleteLatestUser(conversationId, userMessage);
        messages.insertAssistant(conversationId, GuardrailService.REFUSAL);
        return new ChatResult(GuardrailService.REFUSAL, null, null);
      }
      List<Message> conversation = modelMessages(messages.last(conversationId));
      ChatResponse response = callModel(conversation, "chat");
      int handled = 0;
      while (true) {
        AssistantMessage output = outputOf(response);
        if (!output.hasToolCalls()) {
          String answer = finish(text(output.getText()), customerId, conversation, true);
          messages.insertAssistant(conversationId, answer);
          return new ChatResult(answer, null, null);
        }
        messages.insertAssistantToolCall(
            conversationId, blankToNull(output.getText()), toolCallsJson(output.getToolCalls()));
        List<ToolResponse> results = new ArrayList<>();
        List<ToolCall> cleanCalls = new ArrayList<>();
        boolean limitReached = false;
        List<ToolCall> calls = output.getToolCalls();
        for (int index = 0; index < calls.size(); index++) {
          ToolCall call = calls.get(index);
          if (handled >= CAP) {
            limitReached = true;
            if (guardrails.isWrite(call.name())) {
              audit(conversationId, customerId, call.name(), argsOrEmpty(strip(call.arguments())), null, "BLOCKED");
            }
            break;
          }
          Step step = handle(conversationId, customerId, call);
          handled++;
          cleanCalls.add(new ToolCall(call.id(), call.type(), call.name(), sanitize(call.arguments())));
          if (step.approval() != null) {
            for (int later = index + 1; later < calls.size(); later++) {
              messages.insertTool(conversationId, BLOCKED, calls.get(later).id());
            }
            String answer = finish(text(output.getText()), customerId, conversation, true);
            storeCheckedPreamble(conversationId, output.getText(), answer);
            return new ChatResult(blankToNull(answer), null, step.approval());
          }
          results.add(step.response());
        }
        if (limitReached) {
          String answer = finish(GuardrailService.LIMIT, customerId, conversation, false);
          messages.insertAssistant(conversationId, answer);
          return new ChatResult(answer, null, null);
        }
        conversation.add(new AssistantMessage(text(output.getText()), Map.of(), cleanCalls));
        conversation.add(new ToolResponseMessage(wrap(results)));
        response = callModel(conversation, "chat");
      }
    } finally {
      guardrails.finishTurn();
      traces.end();
    }
  }

  public String speakOnce(UUID conversationId, String customerId) {
    traces.begin(conversationId);
    try {
      List<Message> conversation = modelMessages(messages.last(conversationId));
      ChatResponse response = callModel(conversation, "chat");
      return finish(text(outputOf(response).getText()), customerId, conversation, true);
    } finally {
      traces.end();
    }
  }

  private void storeCheckedPreamble(UUID conversationId, String original, String checked) {
    if (java.util.Objects.equals(blankToNull(original), blankToNull(checked))) {
      return;
    }
    messages.updateLatestAssistantContent(conversationId, blankToNull(checked));
  }

  private Step handle(UUID conversationId, String customerId, ToolCall call) {
    long start = System.nanoTime();
    guardrails.markTool();
    String name = call.name() == null ? "" : call.name();
    Tier tier = Tier.of(name);
    JsonNode args = strip(call.arguments());
    String input = argsOrEmpty(args);
    if (tier == Tier.UNKNOWN) {
      messages.insertTool(conversationId, BLOCKED, call.id());
      recordTool(name, input, BLOCKED, start, "BLOCKED");
      return Step.tool(new ToolResponse(call.id(), name, BLOCKED));
    }
    if (args == null || !valid(name, args)) {
      messages.insertTool(conversationId, BLOCKED, call.id());
      if (tier.write()) {
        audit(conversationId, customerId, name, argsOrEmpty(args), null, "BLOCKED");
      }
      recordTool(name, input, BLOCKED, start, "BLOCKED");
      return Step.tool(new ToolResponse(call.id(), name, BLOCKED));
    }
    if (!guardrails.allowToolCall(customerId)) {
      messages.insertTool(conversationId, BLOCKED, call.id());
      if (tier.write()) {
        audit(conversationId, customerId, name, argsOrEmpty(args), null, "BLOCKED");
      }
      recordTool(name, input, BLOCKED, start, "BLOCKED");
      return Step.tool(new ToolResponse(call.id(), name, BLOCKED));
    }
    if (tier == Tier.HIGH_WRITE) {
      ApprovalNotice notice = approvals.pending(conversationId, customerId, name, call.id(), args);
      return Step.approval(notice);
    }
    String raw;
    try {
      raw = execute(name, args);
    } catch (RuntimeException ex) {
      recordTool(name, input, ex.getMessage(), start, "ERROR");
      throw ex;
    }
    messages.insertTool(conversationId, raw, call.id());
    if (tier == Tier.LOW_WRITE) {
      String auditJson = supportTools.consumeWriteArgs();
      boolean error = supportTools.consumeWriteError();
      audit(conversationId, customerId, name, auditJson == null ? argsOrEmpty(args) : auditJson, null, error ? "ERROR" : "OK");
      recordTool(name, input, raw, start, error ? "ERROR" : "OK");
    } else {
      recordTool(name, input, raw, start, "OK");
    }
    return Step.tool(new ToolResponse(call.id(), name, raw == null ? "" : raw));
  }

  private void recordTool(String name, String input, String output, long start, String status) {
    traces.tool(name, input, output, latencyMs(start), status);
  }

  private String execute(String name, JsonNode args) {
    ToolCallEvents.running(name);
    return switch (name) {
      case "search_knowledge_base" -> knowledgeTools.searchKnowledgeBase(new KnowledgeQuery(args.path("query").asText("")));
      case "get_account_summary" -> accountTools.getAccountSummary();
      case "list_transactions" -> accountTools.listTransactions(transactions(args));
      case "get_fee_quote" -> supportTools.getFeeQuote(fee(args));
      case "get_ticket_status" -> supportTools.getTicketStatus(new TicketStatusQuery(args.path("ticketId").asText("")));
      case "create_ticket" -> supportTools.createTicket(ticket(args));
      default -> BLOCKED;
    };
  }

  private String finish(String answer, String customerId, List<Message> conversation, boolean allowRepair) {
    if (KbSearchSession.searchRan() && KbSearchSession.get().isEmpty()) {
      guardrails.markOutput();
      return ChatService.UNKNOWN_OFFER;
    }
    if (!allowRepair) {
      guardrails.markOutput();
      return answer;
    }
    return guardrails.finishOutput(answer, customerId, instruction -> repair(conversation, instruction));
  }

  private String repair(List<Message> conversation, String instruction) {
    List<Message> messagesForRepair = new ArrayList<>(conversation);
    messagesForRepair.add(new UserMessage(instruction));
    String text = outputOf(callModel(messagesForRepair, "repair")).getText();
    return text == null ? "" : text;
  }

  private ChatResponse callModel(List<Message> conversation, String name) {
    long start = System.nanoTime();
    String promptText = promptText(conversation);
    var spec = chatClient.prompt()
        .system(systemPrompt.text())
        .options(DefaultToolCallingChatOptions.builder().internalToolExecutionEnabled(false).build());
    if (!conversation.isEmpty()) {
      spec = spec.messages(conversation);
    }
    ChatResponse response = spec.call().chatResponse();
    if (response == null || response.getResult() == null || response.getResult().getOutput() == null) {
      throw new IllegalStateException("The model returned no result.");
    }
    String completion = completionText(outputOf(response));
    traces.llm(
        name,
        promptText,
        completion,
        CostCalculator.tokens(promptText),
        CostCalculator.tokens(completion),
        latencyMs(start));
    return response;
  }

  private String promptText(List<Message> conversation) {
    StringBuilder builder = new StringBuilder(systemPrompt.text());
    for (Message message : conversation) {
      builder.append('\n');
      if (message.getText() != null) {
        builder.append(message.getText());
      }
      if (message instanceof AssistantMessage assistant && assistant.hasToolCalls()) {
        for (ToolCall call : assistant.getToolCalls()) {
          builder.append(call.name()).append(call.arguments());
        }
      }
    }
    return builder.toString();
  }

  private static String completionText(AssistantMessage output) {
    StringBuilder builder = new StringBuilder(text(output.getText()));
    if (output.hasToolCalls()) {
      for (ToolCall call : output.getToolCalls()) {
        builder.append(call.name()).append(call.arguments());
      }
    }
    return builder.toString();
  }

  private static int latencyMs(long start) {
    return (int) Math.min(Integer.MAX_VALUE, (System.nanoTime() - start) / 1_000_000L);
  }

  private List<Message> modelMessages(List<StoredMessage> rows) {
    List<Message> conversation = new ArrayList<>();
    for (Message message : memoryWindow.toPriorMessages(rows)) {
      if (message instanceof ToolResponseMessage tool) {
        conversation.add(new ToolResponseMessage(wrap(tool.getResponses())));
      } else {
        conversation.add(message);
      }
    }
    return conversation;
  }

  private List<ToolResponse> wrap(List<ToolResponse> responses) {
    guardrails.markPrompt();
    List<ToolResponse> wrapped = new ArrayList<>();
    for (ToolResponse response : responses) {
      wrapped.add(new ToolResponse(response.id(), response.name(), guardrails.wrap(response.responseData())));
    }
    return wrapped;
  }

  private void audit(
      UUID conversationId, String customerId, String tool, String argsJson, UUID approvalId, String result) {
    audits.insert(conversationId, customerId, tool.toUpperCase(Locale.ROOT), argsJson, approvalId, result);
  }

  private String toolCallsJson(List<ToolCall> toolCalls) {
    ArrayNode array = objectMapper.createArrayNode();
    for (ToolCall call : toolCalls) {
      ObjectNode node = array.addObject();
      node.put("id", call.id());
      node.put("type", call.type());
      node.put("name", call.name());
      node.put("arguments", sanitize(call.arguments()));
    }
    try {
      return objectMapper.writeValueAsString(array);
    } catch (Exception ex) {
      throw new IllegalStateException("The tool call JSON is invalid.", ex);
    }
  }

  private String sanitize(String arguments) {
    JsonNode stripped = strip(arguments);
    if (stripped == null) {
      return "{}";
    }
    try {
      return objectMapper.writeValueAsString(stripped);
    } catch (Exception ex) {
      return "{}";
    }
  }

  private JsonNode strip(String arguments) {
    if (arguments == null || arguments.isBlank()) {
      return objectMapper.createObjectNode();
    }
    try {
      JsonNode node = objectMapper.readTree(arguments);
      if (!node.isObject()) {
        return null;
      }
      ObjectNode copy = ((ObjectNode) node).deepCopy();
      copy.remove("customerId");
      copy.remove("idempotencyKey");
      if (copy.has("priority") && copy.get("priority").isTextual() && copy.get("priority").asText().isBlank()) {
        copy.remove("priority");
      }
      return copy;
    } catch (Exception ex) {
      return null;
    }
  }

  private String argsOrEmpty(JsonNode args) {
    if (args == null) {
      return "{}";
    }
    try {
      return objectMapper.writeValueAsString(args);
    } catch (Exception ex) {
      return "{}";
    }
  }

  private boolean valid(String name, JsonNode args) {
    return switch (name) {
      case "search_knowledge_base" -> only(args, "query") && requiredText(args, "query");
      case "get_account_summary" -> args.size() == 0;
      case "list_transactions" -> only(args, "fromDate", "toDate", "type", "limit")
          && optionalText(args, "fromDate")
          && optionalText(args, "toDate")
          && optionalText(args, "type")
          && optionalLimit(args);
      case "get_fee_quote" -> only(args, "type", "amount", "destinationCountry")
          && requiredText(args, "type")
          && args.path("amount").isNumber()
          && optionalText(args, "destinationCountry");
      case "get_ticket_status" -> only(args, "ticketId") && requiredText(args, "ticketId");
      case "create_ticket" -> validTicket(args);
      case "block_sim" -> only(args, "reason") && requiredText(args, "reason");
      case "raise_dispute" -> only(args, "transactionId", "reason")
          && uuidText(args, "transactionId")
          && requiredText(args, "reason");
      default -> false;
    };
  }

  private boolean validTicket(JsonNode args) {
    if (!only(args, "category", "summary", "priority")) {
      return false;
    }
    if (!requiredText(args, "category") || !CATEGORIES.contains(args.get("category").asText())) {
      return false;
    }
    if (!requiredText(args, "summary")) {
      return false;
    }
    if (!args.has("priority") || args.get("priority").isNull()) {
      return true;
    }
    return args.get("priority").isTextual() && PRIORITIES.contains(args.get("priority").asText());
  }

  private static boolean only(JsonNode args, String... allowed) {
    Set<String> names = new java.util.HashSet<>();
    args.fieldNames().forEachRemaining(names::add);
    names.removeAll(Set.of(allowed));
    return names.isEmpty();
  }

  private static boolean requiredText(JsonNode args, String field) {
    JsonNode node = args.get(field);
    return node != null && node.isTextual() && !node.asText().isBlank();
  }

  private static boolean optionalText(JsonNode args, String field) {
    if (!args.has(field) || args.get(field).isNull()) {
      return true;
    }
    return args.get(field).isTextual();
  }

  private static boolean optionalLimit(JsonNode args) {
    if (!args.has("limit") || args.get("limit").isNull()) {
      return true;
    }
    return args.get("limit").isIntegralNumber();
  }

  private static boolean uuidText(JsonNode args, String field) {
    if (!requiredText(args, field)) {
      return false;
    }
    try {
      UUID.fromString(args.get(field).asText());
      return true;
    } catch (IllegalArgumentException ex) {
      return false;
    }
  }

  private static ListTransactionsQuery transactions(JsonNode args) {
    return new ListTransactionsQuery(
        textOrNull(args, "fromDate"),
        textOrNull(args, "toDate"),
        textOrNull(args, "type"),
        args.has("limit") && args.get("limit").isIntegralNumber() ? args.get("limit").asInt() : null);
  }

  private static FeeQuoteQuery fee(JsonNode args) {
    BigDecimal amount = args.path("amount").decimalValue();
    return new FeeQuoteQuery(args.path("type").asText(), amount, textOrNull(args, "destinationCountry"));
  }

  private static CreateTicketQuery ticket(JsonNode args) {
    return new CreateTicketQuery(args.path("category").asText(), args.path("summary").asText(), textOrNull(args, "priority"));
  }

  private static String textOrNull(JsonNode args, String field) {
    if (!args.has(field) || args.get(field).isNull()) {
      return null;
    }
    String value = args.get(field).asText();
    return value.isBlank() ? null : value;
  }

  private static AssistantMessage outputOf(ChatResponse response) {
    return response.getResult().getOutput();
  }

  private static String text(String value) {
    return value == null ? "" : value;
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }

  private enum Tier {
    READ,
    LOW_WRITE,
    HIGH_WRITE,
    UNKNOWN;

    static Tier of(String name) {
      return switch (name) {
        case "search_knowledge_base", "get_account_summary", "list_transactions", "get_fee_quote", "get_ticket_status" -> READ;
        case "create_ticket" -> LOW_WRITE;
        case "block_sim", "raise_dispute" -> HIGH_WRITE;
        default -> UNKNOWN;
      };
    }

    boolean write() {
      return this == LOW_WRITE || this == HIGH_WRITE;
    }
  }

  private record Step(ToolResponse response, ApprovalNotice approval) {
    static Step tool(ToolResponse response) {
      return new Step(response, null);
    }

    static Step approval(ApprovalNotice approval) {
      return new Step(null, approval);
    }
  }
}
