export function ApprovalCard({
  summary,
  expiresAt,
  now,
  busy,
  onConfirm,
  onReject,
}: {
  summary: string;
  expiresAt: string;
  now: number;
  busy: boolean;
  onConfirm: () => void;
  onReject: () => void;
}) {
  const remaining = Date.parse(expiresAt) - now;
  const expired = Number.isNaN(remaining) || remaining <= 0;
  return (
    <section className="approval">
      <p>{summary}</p>
      <p className="countdown">{expired ? "Expired" : formatClock(remaining)}</p>
      <div className="row">
        <button type="button" disabled={busy || expired} onClick={onConfirm}>
          Confirm
        </button>
        <button type="button" disabled={busy || expired} onClick={onReject}>
          Reject
        </button>
      </div>
    </section>
  );
}

function formatClock(remainingMs: number): string {
  const total = Math.ceil(remainingMs / 1000);
  const minutes = Math.floor(total / 60);
  const seconds = total % 60;
  return String(minutes).padStart(2, "0") + ":" + String(seconds).padStart(2, "0");
}
