// Refresh-token rotation shared by the web and desktop API clients. The backend treats a
// token presented twice as theft and ends every session, so each token is spent once.
// Kept free of imports so the node test runner can load it directly.

export interface Session {
  refreshToken: string | null;
  userId: string | undefined;
}

export interface RefreshDeps<T> {
  current: () => Session;
  // adopts whatever another tab has stored since
  reload: () => Promise<void> | void;
  // one holder at a time across every tab
  lock: (run: () => Promise<boolean>) => Promise<boolean>;
  // null when the server rejects the token; throws when it could not decide (offline, 429, 5xx)
  exchange: (refreshToken: string) => Promise<T | null>;
  save: (session: T) => Promise<void> | void;
  // revokes a session that arrived after the person signed out
  discard: (session: T) => void;
}

/** Resolves true when the caller should retry with the current token, false when the session is over. */
export function createRefresher<T>(deps: RefreshDeps<T>): () => Promise<boolean> {
  const { current, reload, lock, exchange, save, discard } = deps;
  let inFlight: Promise<boolean> | null = null;

  // The stored session is no longer the one this request started with.
  function superseded(before: Session, after: Session): boolean {
    if (!after.refreshToken) return false;
    // never replay one person's request with another person's token
    if (after.userId !== before.userId) throw new Error("The signed-in account changed. Try again.");
    return true;
  }

  async function refresh(): Promise<boolean> {
    const before = current();
    const { refreshToken } = before;
    if (!refreshToken) return false;
    return lock(async () => {
      await reload();
      const now = current();
      if (now.refreshToken !== refreshToken) return superseded(before, now);

      const session = await exchange(refreshToken);
      const after = current();
      if (after.refreshToken !== refreshToken) {
        // signed out while the request was out: stay signed out
        if (session) discard(session);
        return superseded(before, after);
      }
      if (!session) return false;
      await save(session);
      return true;
    });
  }

  return () => {
    inFlight ??= refresh().finally(() => {
      inFlight = null;
    });
    return inFlight;
  };
}
