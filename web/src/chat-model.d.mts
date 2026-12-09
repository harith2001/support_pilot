export type SseEvent = {
  event: string;
  data: string;
};

export function parseSse(buffer: string): { events: SseEvent[]; rest: string };

export function citationHref(docId: string, section: string): string | null;

export function inputLocked(expiresAt: string | null, nowMs: number): boolean;

export function toolActivityLine(name: string): string;

export function bannerText(input: {
  code?: string;
  message?: string;
  httpStatus?: number;
  error?: string;
  aborted?: boolean;
}): string;
