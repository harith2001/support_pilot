import { useState } from "react";
import { setToken } from "../session.mjs";
import { ErrorBanner } from "./ErrorBanner";

const PERSONAS = [
  { id: "C-1001", name: "Nimal" },
  { id: "C-1002", name: "Kamala" },
  { id: "C-1003", name: "Ruwan" },
  { id: "C-1004", name: "Shalini" },
  { id: "C-1005", name: "Test attacker" },
];

export function LoginPicker({ onLoggedIn }: { onLoggedIn: () => void }) {
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function choose(customerId: string) {
    setBusy(true);
    setError("");
    try {
      const response = await fetch("/api/auth/demo-login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ customerId }),
      });
      const body = await readJson(response);
      if (!response.ok || typeof body.token !== "string") {
        setError(textField(body.message, "The login failed."));
        return;
      }
      setToken(body.token);
      onLoggedIn();
    } catch {
      setError("The login failed.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="login">
      <h1>Demo login</h1>
      <p>This login is a demo. Select a seeded persona.</p>
      <div className="persona-list">
        {PERSONAS.map((persona) => (
          <button key={persona.id} type="button" disabled={busy} onClick={() => void choose(persona.id)}>
            {persona.name}
            <span>{persona.id}</span>
          </button>
        ))}
      </div>
      <ErrorBanner message={error} />
    </section>
  );
}

async function readJson(response: Response): Promise<Record<string, unknown>> {
  try {
    const value: unknown = await response.json();
    if (value && typeof value === "object") {
      return value as Record<string, unknown>;
    }
  } catch {
    return {};
  }
  return {};
}

function textField(value: unknown, fallback: string): string {
  return typeof value === "string" && value.trim() !== "" ? value : fallback;
}
