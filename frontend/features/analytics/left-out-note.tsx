/** Says what a rupee total leaves out. Renders nothing when everything is in rupees. */
export function LeftOutNote({ count, className }: { count: number | undefined; className?: string }) {
  if (!count) return null;
  return (
    <p className={className ?? "text-xs text-ink-meta"}>
      Totals are in rupees. {count} transaction{count === 1 ? "" : "s"} in other currencies not included.
    </p>
  );
}
