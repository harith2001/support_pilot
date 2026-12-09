export function parseSse(buffer) {
  const normalized = String(buffer ?? "").replace(/\r\n/g, "\n");
  const parts = normalized.split("\n\n");
  const complete = normalized.endsWith("\n\n");
  const rest = complete ? "" : parts.pop() ?? "";
  const events = [];
  for (const part of parts) {
    if (part.trim() === "") {
      continue;
    }
    let event = "message";
    const dataLines = [];
    for (const line of part.split("\n")) {
      if (line.startsWith(":")) {
        continue;
      }
      if (line.startsWith("event:")) {
        event = line.slice(6).trim();
      } else if (line.startsWith("data:")) {
        let value = line.slice(5);
        if (value.startsWith(" ")) {
          value = value.slice(1);
        }
        dataLines.push(value);
      }
    }
    events.push({ event, data: dataLines.join("\n") });
  }
  return { events, rest };
}

export function citationHref(docId, section) {
  if (typeof docId !== "string" || !/^[a-z0-9-]+$/.test(docId)) {
    return null;
  }
  if (typeof section !== "string") {
    return null;
  }
  return "/kb/" + docId + ".md#" + encodeURIComponent(section);
}

export function inputLocked(expiresAt, nowMs) {
  if (expiresAt == null || expiresAt === "") {
    return false;
  }
  const expiry = Date.parse(expiresAt);
  if (Number.isNaN(expiry)) {
    return false;
  }
  return expiry > nowMs;
}

export function toolActivityLine(name) {
  switch (name) {
    case "search_knowledge_base":
      return "Searching the knowledge base";
    case "get_account_summary":
      return "Looking up the account";
    case "list_transactions":
      return "Looking up transactions";
    case "get_fee_quote":
      return "Looking up the fee";
    case "get_ticket_status":
      return "Looking up the ticket";
    case "create_ticket":
      return "Creating a ticket";
    case "block_sim":
      return "Blocking the SIM";
    case "raise_dispute":
      return "Raising a dispute";
    default:
      return "Working";
  }
}

export function bannerText(input) {
  const source = input ?? {};
  const code = typeof source.code === "string" ? source.code : "";
  if (source.aborted === true || code === "LLM_TIMEOUT") {
    return "The assistant timed out. Try again.";
  }
  if (code === "RATE_LIMIT") {
    return "The assistant is busy. Wait and try again.";
  }
  if (code === "TURN_OPEN") {
    return "The last request is still running.";
  }
  if (source.httpStatus === 409 && source.error === "APPROVAL_EXPIRED") {
    return "This approval has expired. Send the request again.";
  }
  if (typeof source.message === "string" && source.message.trim() !== "") {
    return source.message;
  }
  return "The request failed.";
}
