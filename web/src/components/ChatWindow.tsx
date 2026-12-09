import { useEffect, useRef, useState, type FormEvent } from "react";
import { bannerText, inputLocked, parseSse, toolActivityLine } from "../chat-model.mjs";
import { getToken } from "../session.mjs";
import { ApprovalCard } from "./ApprovalCard";
import { ErrorBanner } from "./ErrorBanner";
import { MessageBubble, type Citation } from "./MessageBubble";
import { ToolActivity } from "./ToolActivity";
import { TracePanel, type TraceRow } from "./TracePanel";

type ChatMessage = {
  id: number;
  role: "user" | "assistant";
  text: string;
  citations: Citation[];
  activities: string[];
};

type PendingApproval = {
  approvalId: string;
  summary: string;
  expiresAt: string;
};

export function ChatWindow({ onOpenCitation }: { onOpenCitation: (citation: Citation) => void }) {
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [draft, setDraft] = useState("");
  const [banner, setBanner] = useState("");
  const [busy, setBusy] = useState(false);
  const [pending, setPending] = useState<PendingApproval | null>(null);
  const [now, setNow] = useState(() => Date.now());
  const [steps, setSteps] = useState<TraceRow[]>([]);
  const conversationId = useRef<string | null>(null);
  const nextId = useRef(1);

  useEffect(() => {
    if (pending === null) {
      return;
    }
    const timer = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(timer);
  }, [pending]);

  const locked = busy || inputLocked(pending === null ? null : pending.expiresAt, now);

  function takeId(): number {
    const id = nextId.current;
    nextId.current += 1;
    return id;
  }

  function updateAssistant(id: number, change: (message: ChatMessage) => ChatMessage) {
    setMessages((current) => current.map((message) => (message.id === id ? change(message) : message)));
  }

  async function send(event: FormEvent) {
    event.preventDefault();
    const message = draft.trim();
    if (message === "" || locked) {
      return;
    }
    const userId = takeId();
    setDraft("");
    setBanner("");
    setBusy(true);
    setMessages((current) => [
      ...current,
      { id: userId, role: "user", text: message, citations: [], activities: [] },
    ]);
    const body: { message: string; conversationId?: string } = { message };
    if (conversationId.current !== null) {
      body.conversationId = conversationId.current;
    }
    try {
      const response = await fetch("/api/chat", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Accept: "text/event-stream, application/json",
          Authorization: "Bearer " + getToken(),
        },
        body: JSON.stringify(body),
      });
      if (!response.ok) {
        const errorBody = await readJson(response);
        setMessages((current) => current.filter((message) => message.id !== userId));
        setBanner(bannerText({ message: textField(errorBody.message) }));
        return;
      }
      const headerId = response.headers.get("X-Conversation-Id");
      if (headerId !== null && headerId !== "") {
        conversationId.current = headerId;
      }
      const assistantId = takeId();
      setMessages((current) => [
        ...current,
        { id: assistantId, role: "assistant", text: "", citations: [], activities: [] },
      ]);
      await readStream(response, userId, assistantId);
    } catch (error) {
      if (isTimeout(error)) {
        setBanner(bannerText({ aborted: true }));
      } else {
        setBanner(bannerText({}));
      }
    } finally {
      setBusy(false);
    }
  }

  async function readStream(response: Response, userId: number, assistantId: number) {
    const reader = response.body?.getReader();
    if (reader === undefined) {
      setBanner(bannerText({}));
      return;
    }
    const decoder = new TextDecoder();
    let rest = "";
    let finished = false;
    while (true) {
      const chunk = await reader.read();
      if (chunk.done) {
        break;
      }
      rest += decoder.decode(chunk.value, { stream: true });
      const parsed = parseSse(rest);
      rest = parsed.rest;
      for (const event of parsed.events) {
        if (event.event === "done" || event.event === "error") {
          finished = true;
        }
        if (event.event === "error" && parseData(event.data).code === "TURN_OPEN") {
          setMessages((current) => current.filter((message) => message.id !== userId && message.id !== assistantId));
        }
        applyEvent(event.event, event.data, assistantId);
      }
    }
    if (!finished) {
      setBanner(bannerText({ aborted: true }));
    }
  }

  function applyEvent(event: string, data: string, assistantId: number) {
    const payload = parseData(data);
    if (event === "token") {
      const text = textField(payload.text);
      updateAssistant(assistantId, (message) => ({ ...message, text: message.text + text }));
      return;
    }
    if (event === "tool_call") {
      const line = toolActivityLine(textField(payload.name));
      updateAssistant(assistantId, (message) => ({ ...message, activities: [...message.activities, line] }));
      return;
    }
    if (event === "citation") {
      const citation = readCitation(payload);
      if (citation !== null) {
        updateAssistant(assistantId, (message) => ({ ...message, citations: [...message.citations, citation] }));
      }
      return;
    }
    if (event === "approval_required") {
      const approval = readApproval(payload);
      if (approval !== null) {
        setPending(approval);
        setNow(Date.now());
      }
      return;
    }
    if (event === "error") {
      setBanner(bannerText({ code: textField(payload.code), message: textField(payload.message) }));
      return;
    }
    if (event === "done") {
      void loadTraces();
    }
  }

  async function loadTraces() {
    const id = conversationId.current;
    if (id === null) {
      return;
    }
    try {
      const response = await fetch("/api/traces/" + id, {
        headers: { Authorization: "Bearer " + getToken() },
      });
      if (!response.ok) {
        return;
      }
      setSteps(readSteps(await response.json()));
    } catch {
      setSteps([]);
    }
  }

  async function decide(action: "confirm" | "reject") {
    if (pending === null || busy) {
      return;
    }
    setBusy(true);
    setBanner("");
    try {
      const response = await fetch("/api/approvals/" + pending.approvalId + "/" + action, {
        method: "POST",
        headers: { Authorization: "Bearer " + getToken() },
      });
      const body = await readJson(response);
      if (response.status === 409 && body.error === "APPROVAL_EXPIRED") {
        setBanner(bannerText({ httpStatus: 409, error: "APPROVAL_EXPIRED" }));
        return;
      }
      if (!response.ok) {
        setBanner(bannerText({ message: textField(body.message) }));
        return;
      }
      const citation = readCitation(body.citation);
      setMessages((current) => [
        ...current,
        {
          id: takeId(),
          role: "assistant",
          text: textField(body.message),
          citations: citation === null ? [] : [citation],
          activities: [],
        },
      ]);
      setPending(null);
      void loadTraces();
    } catch {
      setBanner(bannerText({}));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="chat">
      <header>
        <h1>SupportPilot</h1>
        <p>Demo session</p>
      </header>
      <div className="log">
        {messages.map((message) => (
          <div key={message.id}>
            {message.activities.map((line, index) => (
              <ToolActivity key={message.id + "-activity-" + index} line={line} />
            ))}
            {message.role === "user" || message.text !== "" || message.citations.length > 0 ? (
              <MessageBubble
                role={message.role}
                text={message.text}
                citations={message.citations}
                onOpenCitation={onOpenCitation}
              />
            ) : null}
          </div>
        ))}
        {pending !== null ? (
          <ApprovalCard
            summary={pending.summary}
            expiresAt={pending.expiresAt}
            now={now}
            busy={busy}
            onConfirm={() => void decide("confirm")}
            onReject={() => void decide("reject")}
          />
        ) : null}
      </div>
      <ErrorBanner message={banner} />
      <form onSubmit={(event) => void send(event)}>
        <input
          aria-label="Message"
          value={draft}
          disabled={locked}
          onChange={(event) => setDraft(event.target.value)}
        />
        <button type="submit" disabled={locked || draft.trim() === ""}>
          Send
        </button>
      </form>
      <TracePanel steps={steps} />
    </section>
  );
}

function isTimeout(error: unknown): boolean {
  return error instanceof DOMException && (error.name === "TimeoutError" || error.name === "AbortError");
}

function parseData(data: string): Record<string, unknown> {
  try {
    const value: unknown = JSON.parse(data);
    if (value && typeof value === "object") {
      return value as Record<string, unknown>;
    }
  } catch {
    return {};
  }
  return {};
}

async function readJson(response: Response): Promise<Record<string, unknown>> {
  try {
    const value: unknown = await response.json();
    if (value && typeof value === "object" && !Array.isArray(value)) {
      return value as Record<string, unknown>;
    }
  } catch {
    return {};
  }
  return {};
}

function textField(value: unknown): string {
  return typeof value === "string" ? value : "";
}

function readCitation(value: unknown): Citation | null {
  if (value === null || typeof value !== "object") {
    return null;
  }
  const record = value as Record<string, unknown>;
  if (typeof record.docId !== "string" || typeof record.section !== "string") {
    return null;
  }
  const title = typeof record.title === "string" ? record.title : record.section;
  return { docId: record.docId, section: record.section, title };
}

function readApproval(payload: Record<string, unknown>): PendingApproval | null {
  if (
    typeof payload.approvalId !== "string" ||
    typeof payload.summary !== "string" ||
    typeof payload.expiresAt !== "string"
  ) {
    return null;
  }
  return { approvalId: payload.approvalId, summary: payload.summary, expiresAt: payload.expiresAt };
}

function readSteps(value: unknown): TraceRow[] {
  if (!Array.isArray(value)) {
    return [];
  }
  const rows: TraceRow[] = [];
  for (const item of value) {
    if (item === null || typeof item !== "object") {
      continue;
    }
    const record = item as Record<string, unknown>;
    if (typeof record.traceId !== "string" || typeof record.name !== "string") {
      continue;
    }
    rows.push({
      traceId: record.traceId,
      name: record.name,
      latencyMs: numberOrNull(record.latencyMs),
      promptTokens: numberOrNull(record.promptTokens),
      completionTokens: numberOrNull(record.completionTokens),
      costUsd: numberOrNull(record.costUsd),
    });
  }
  return rows;
}

function numberOrNull(value: unknown): number | null {
  return typeof value === "number" ? value : null;
}
