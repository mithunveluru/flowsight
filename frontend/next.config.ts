import type { NextConfig } from "next";

const production = process.env.NODE_ENV === "production";
const api = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";

// The session token lives in local storage, so the policy's job is to stop a script from
// elsewhere loading at all and to stop data leaving for any host but the API.
// ponytail: inline scripts stay allowed (Next.js streams its data through them); per-request
// nonces would close that but make every page dynamic.
const contentSecurityPolicy = [
  "default-src 'self'",
  `script-src 'self' 'unsafe-inline'${production ? "" : " 'unsafe-eval'"}`,
  "style-src 'self' 'unsafe-inline'",
  "img-src 'self' data: blob:",
  "font-src 'self' data:",
  `connect-src 'self' ${api}${production ? "" : " ws:"}`,
  "object-src 'none'",
  "base-uri 'none'",
  "form-action 'self'",
  "frame-ancestors 'none'",
].join("; ");

// Baseline security headers for every route.
const securityHeaders = [
  { key: "X-Content-Type-Options", value: "nosniff" },
  { key: "X-Frame-Options", value: "DENY" },
  { key: "Content-Security-Policy", value: contentSecurityPolicy },
  { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
  {
    key: "Permissions-Policy",
    value: "camera=(), microphone=(), geolocation=(), payment=(), usb=()",
  },
];

// Routes renamed to match their navigation labels. Temporary (307) for one
// release so the old names can still be reused if needed, then permanent.
export const renamedRoutes: [from: string, to: string][] = [
  ["/dashboard/transactions/new", "/dashboard/capture/manual"],
  ["/dashboard/receipts/upload", "/dashboard/capture/receipt"],
  ["/dashboard/analytics", "/dashboard/trends"],
  ["/dashboard/insights", "/dashboard/habits"],
  ["/dashboard/leaks", "/dashboard/drains"],
  ["/dashboard/recurring", "/dashboard/subscriptions"],
  ["/dashboard/simulate", "/dashboard/what-if"],
];

const nextConfig: NextConfig = {
  output: "standalone",
  // the ui-kit gallery is app/ui-kit/page.dev.tsx, so it only exists outside production builds
  pageExtensions: process.env.NODE_ENV === "production" ? ["tsx", "ts"] : ["tsx", "ts", "dev.tsx"],
  async headers() {
    return [{ source: "/:path*", headers: securityHeaders }];
  },
  async redirects() {
    return renamedRoutes.map(([source, destination]) => ({ source, destination, permanent: false }));
  },
};

export default nextConfig;
