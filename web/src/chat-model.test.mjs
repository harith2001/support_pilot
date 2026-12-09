import assert from "node:assert/strict";
import test from "node:test";
import { bannerText, citationHref, inputLocked, parseSse } from "./chat-model.mjs";

test("two token events append in order", () => {
  const buffer = 'event:token\ndata:{"text":"Your SIM "}\n\nevent:token\ndata:{"text":"is blocked."}\n\n';
  const parsed = parseSse(buffer);
  assert.equal(parsed.events.length, 2);
  assert.equal(parsed.events[0].event, "token");
  assert.equal(parsed.events[1].event, "token");
  const text = parsed.events.map((event) => JSON.parse(event.data).text).join("");
  assert.equal(text, "Your SIM is blocked.");
});

test("citation href uses the doc id and the section", () => {
  assert.equal(citationHref("account-limits", "Daily limit"), "/kb/account-limits.md#Daily%20limit");
  assert.equal(citationHref("../secret", "Daily limit"), null);
});

test("a busy turn tells the user to wait", () => {
  assert.equal(bannerText({ code: "TURN_OPEN" }), "The last request is still running.");
});

test("input stays locked until the approval expires", () => {
  const now = Date.parse("2026-12-09T12:00:00.000Z");
  assert.equal(inputLocked("2026-12-09T12:05:00.000Z", now), true);
  assert.equal(inputLocked("2026-12-09T11:59:00.000Z", now), false);
  assert.equal(inputLocked(null, now), false);
});
