import { useState } from "react";

export type TraceRow = {
  traceId: string;
  name: string;
  latencyMs: number | null;
  promptTokens: number | null;
  completionTokens: number | null;
  costUsd: number | null;
};

export function TracePanel({ steps }: { steps: TraceRow[] }) {
  const [open, setOpen] = useState(false);
  const latest = steps.length === 0 ? null : steps[steps.length - 1].traceId;
  const rows = latest === null ? [] : steps.filter((step) => step.traceId === latest);
  return (
    <section className="trace">
      <button type="button" onClick={() => setOpen((value) => !value)}>
        Dev
      </button>
      {open ? (
        rows.length === 0 ? (
          <p>No steps.</p>
        ) : (
          <table>
            <thead>
              <tr>
                <th>Step</th>
                <th>Latency ms</th>
                <th>Tokens</th>
                <th>Cost</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((step, index) => (
                <tr key={step.traceId + "-" + index}>
                  <td>{step.name}</td>
                  <td>{step.latencyMs === null ? "-" : step.latencyMs}</td>
                  <td>{(step.promptTokens ?? 0) + (step.completionTokens ?? 0)}</td>
                  <td>{step.costUsd === null ? "-" : step.costUsd}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )
      ) : null}
    </section>
  );
}
