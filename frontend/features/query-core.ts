// Query keys and cache policy shared by every features/*/hooks.ts. Kept free of
// imports so the node test runner can load it directly.

export const queryKeys = {
  analytics: {
    overview: (from: string, to: string) => ["analytics", "overview", from, to] as const,
    trend: (months: number) => ["analytics", "trend", months] as const,
    activityBounds: () => ["analytics", "activity-bounds"] as const,
  },
  transactions: {
    all: () => ["transactions"] as const,
    list: (params: Record<string, string | number | undefined>) => ["transactions", "list", params] as const,
  },
  receipts: {
    list: (page: number, size: number) => ["receipts", "list", page, size] as const,
  },
  insights: () => ["insights"] as const,
  leaks: () => ["leaks"] as const,
  recurring: () => ["recurring"] as const,
  budgets: () => ["budgets"] as const,
  goals: () => ["goals"] as const,
  onboarding: {
    sampleData: () => ["onboarding", "sample-data"] as const,
  },
};

export const STALE_TIME_MS = 30_000;
const MAX_RETRIES = 1;

// Retry network failures and 5xx once; a 4xx will not change on retry.
export function shouldRetryQuery(failureCount: number, error: unknown): boolean {
  if (failureCount >= MAX_RETRIES) return false;
  const status = (error as { status?: unknown } | null)?.status;
  return !(typeof status === "number" && status >= 400 && status < 500);
}

export function isoDate(d: Date): string {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, "0");
  const day = String(d.getDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
}

// A date-only string names a calendar day, so it is read as local midnight. new Date("2026-10-16")
// is UTC midnight, which shows as the 15th west of Greenwich. Timestamps are parsed as usual.
export function parseDate(iso: string): Date {
  return new Date(/^\d{4}-\d{2}-\d{2}$/.test(iso) ? `${iso}T00:00:00` : iso);
}

// From the first of the month, `monthsBack` months earlier, to today.
export function monthToDate(now: Date, monthsBack = 0): { from: string; to: string } {
  return { from: isoDate(new Date(now.getFullYear(), now.getMonth() - monthsBack, 1)), to: isoDate(now) };
}

// First to last day of a month; monthIndex is 0-based and may run past either end of the year.
export function wholeMonth(year: number, monthIndex: number): { from: string; to: string } {
  return { from: isoDate(new Date(year, monthIndex, 1)), to: isoDate(new Date(year, monthIndex + 1, 0)) };
}
