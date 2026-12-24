/** Loads what it can: a part that failed is null, so a view can say so. Rejects only when every part failed. */
export async function settleAll<T extends readonly unknown[]>(
  parts: readonly [...{ [K in keyof T]: Promise<T[K]> }]
): Promise<{ [K in keyof T]: T[K] | null }> {
  const results = await Promise.allSettled(parts);
  const [first] = results;
  if (first.status === "rejected" && results.every((r) => r.status === "rejected")) throw first.reason;
  return results.map((r) => (r.status === "fulfilled" ? r.value : null)) as { [K in keyof T]: T[K] | null };
}
