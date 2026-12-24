import type { AuthResponse } from "@/features/auth/types";
import { createRefresher } from "@/lib/refresh";
import { getToken, setTokens, forceLogout, useAuth } from "~/lib/auth-store";

// Same backend the web app uses — the backend stays the single source of truth.
export const API_BASE =
  (import.meta.env.VITE_API_URL as string | undefined) ?? "http://localhost:8080";

export class ApiError extends Error {
  constructor(
    message: string,
    public readonly status: number,
    public readonly violations?: string[]
  ) {
    super(message);
    this.name = "ApiError";
  }
}

interface RequestOptions extends Omit<RequestInit, "body"> {
  body?: unknown;
  auth?: boolean;
}

type AuthSession = Pick<AuthResponse, "token" | "refreshToken">;

export const refreshTokenPost = (path: "refresh" | "logout", refreshToken: string) =>
  fetch(`${API_BASE}/api/v1/auth/${path}`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ refreshToken }),
  });

const tryRefresh = createRefresher<AuthSession>({
  current: () => {
    const { refreshToken, user } = useAuth.getState();
    return { refreshToken, userId: user?.id };
  },
  // one window owns the stored session, so there is no other holder to wait for or follow
  reload: () => {},
  lock: (run) => run(),
  exchange: async (refreshToken) => {
    const res = await refreshTokenPost("refresh", refreshToken);
    // busy or down says nothing about the session: fail this request, stay signed in
    if (res.status === 429 || res.status >= 500) {
      throw new ApiError("The server is busy. Try again in a moment.", res.status);
    }
    if (!res.ok) return null;
    return res.json().catch(() => null) as Promise<AuthSession | null>;
  },
  save: (s) => setTokens(s.token, s.refreshToken),
  discard: (s) => void refreshTokenPost("logout", s.refreshToken).catch(() => {}),
});

async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { body, auth = true, ...rest } = options;

  const doSend = () => {
    const headers: Record<string, string> = { "Content-Type": "application/json" };
    if (auth) {
      const token = getToken();
      if (token) headers["Authorization"] = `Bearer ${token}`;
    }
    return fetch(`${API_BASE}${path}`, {
      ...rest,
      headers: { ...headers, ...(rest.headers as Record<string, string> | undefined) },
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  };

  let res = await doSend();
  // expired access token: rotate the refresh token once and retry
  if (res.status === 401 && auth && (await tryRefresh())) {
    res = await doSend();
  }
  return handle<T>(res, auth);
}

async function handle<T>(res: Response, auth: boolean): Promise<T> {
  if (!res.ok) {
    // still 401 after any refresh attempt: drop the session, route to login
    if (res.status === 401 && auth) forceLogout();

    let errorBody: { message?: string; violations?: string[] } = {};
    try {
      errorBody = await res.json();
    } catch {
      // non-JSON error body
    }
    throw new ApiError(errorBody.message ?? "Request failed", res.status, errorBody.violations);
  }

  if (res.status === 204) return undefined as T;
  return res.json() as Promise<T>;
}

export const api = {
  get: <T>(path: string, options?: Omit<RequestOptions, "body" | "method">) =>
    request<T>(path, { ...options, method: "GET" }),

  post: <T>(path: string, body: unknown, options?: Omit<RequestOptions, "body" | "method">) =>
    request<T>(path, { ...options, method: "POST", body }),

  patch: <T>(path: string, body: unknown, options?: Omit<RequestOptions, "body" | "method">) =>
    request<T>(path, { ...options, method: "PATCH", body }),

  delete: <T>(path: string, options?: Omit<RequestOptions, "body" | "method">) =>
    request<T>(path, { ...options, method: "DELETE" }),

  // multipart upload; sets auth but lets the browser set the boundary
  upload: async <T>(path: string, form: FormData): Promise<T> => {
    const doSend = () => {
      const token = getToken();
      return fetch(`${API_BASE}${path}`, {
        method: "POST",
        headers: token ? { Authorization: `Bearer ${token}` } : {},
        body: form,
      });
    };
    let res = await doSend();
    if (res.status === 401 && (await tryRefresh())) {
      res = await doSend();
    }
    return handle<T>(res, true);
  },
};
