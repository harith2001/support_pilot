export function renderMarkdown(source: string): string {
  const escaped = escapeHtml(source ?? "");
  const pieces = escaped.split("```");
  let html = "";
  for (let index = 0; index < pieces.length; index += 1) {
    if (index % 2 === 1) {
      const code = pieces[index].replace(/^\n/, "").replace(/\n$/, "");
      html += "<pre><code>" + code + "</code></pre>";
    } else {
      html += formatBlocks(pieces[index]);
    }
  }
  return html;
}

export function documentBody(raw: string): string {
  const text = (raw ?? "").replace(/\r\n/g, "\n").replace(/\r/g, "\n");
  if (!text.startsWith("---\n")) {
    return text;
  }
  const end = text.indexOf("\n---", 4);
  if (end < 0) {
    return text;
  }
  return text.slice(end + 4).replace(/^\n/, "");
}

function escapeHtml(value: string): string {
  return value
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
}

function formatBlocks(text: string): string {
  const lines = text.split("\n");
  let html = "";
  let paragraph: string[] = [];
  let list: string[] = [];

  function flushParagraph() {
    if (paragraph.length === 0) {
      return;
    }
    html += "<p>" + paragraph.map(inline).join("<br>") + "</p>";
    paragraph = [];
  }

  function flushList() {
    if (list.length === 0) {
      return;
    }
    html += "<ul>" + list.map((item) => "<li>" + inline(item) + "</li>").join("") + "</ul>";
    list = [];
  }

  for (const line of lines) {
    const heading = /^(#{1,6}) (.+)$/.exec(line);
    if (heading) {
      flushParagraph();
      flushList();
      const level = heading[1].length;
      html += "<h" + level + ">" + inline(heading[2]) + "</h" + level + ">";
      continue;
    }
    const item = /^[-*] (.+)$/.exec(line);
    if (item) {
      flushParagraph();
      list.push(item[1]);
      continue;
    }
    if (line.trim() === "") {
      flushParagraph();
      flushList();
      continue;
    }
    flushList();
    paragraph.push(line);
  }
  flushParagraph();
  flushList();
  return html;
}

function inline(text: string): string {
  const codes: string[] = [];
  const marked = text.replace(/`([^`]+)`/g, (_match, code: string) => {
    codes.push(code);
    return "\uE000" + (codes.length - 1) + "\uE000";
  });
  const bold = marked.replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>");
  return bold.replace(/\uE000(\d+)\uE000/g, (_match, index: string) => "<code>" + codes[Number(index)] + "</code>");
}
