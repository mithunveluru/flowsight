import { api, refreshTokenPost } from "~/lib/api";
import { useAuth } from "~/lib/auth-store";
import type { AuthResponse, LoginPayload } from "@/features/auth/types";

export const authApi = {
  login: (payload: LoginPayload) =>
    api.post<AuthResponse>("/api/v1/auth/login", payload, { auth: false }),
};

export function signOut(): void {
  const { refreshToken, clear } = useAuth.getState();
  // revoke the session server-side; local sign-out proceeds regardless
  if (refreshToken) void refreshTokenPost("logout", refreshToken).catch(() => {});
  void clear();
}
