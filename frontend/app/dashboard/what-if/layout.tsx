import type { Metadata } from "next";

export const metadata: Metadata = { title: "What-if" };

export default function Layout({ children }: { children: React.ReactNode }) {
  return children;
}
