import { isoDate, parseDate } from "@/features/query-core";

// INR-first formatting helpers, matching the web app's conventions.

export function formatINR(amount: number, opts: { compact?: boolean } = {}): string {
  if (opts.compact) {
    const abs = Math.abs(amount);
    if (abs >= 1_00_00_000) return `₹${(amount / 1_00_00_000).toFixed(1)}Cr`;
    if (abs >= 1_00_000) return `₹${(amount / 1_00_000).toFixed(1)}L`;
    if (abs >= 1_000) return `₹${(amount / 1_000).toFixed(1)}K`;
  }
  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 0,
  }).format(amount);
}

// "12 Jun" style short date from an ISO date string.
export function formatShortDate(iso: string): string {
  const d = parseDate(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleDateString("en-IN", { day: "numeric", month: "short" });
}

// Today's date as yyyy-MM-dd in local time.
export const todayISO = (): string => isoDate(new Date());

// First day of the current ISO week (Monday) as yyyy-MM-dd.
export function weekStartISO(): string {
  const d = new Date();
  d.setDate(d.getDate() - ((d.getDay() + 6) % 7)); // 0 = Monday
  return isoDate(d);
}
