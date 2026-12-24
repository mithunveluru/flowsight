import type { Metadata } from "next";

export const metadata: Metadata = { title: "Import statement" };

export default function Layout({ children }: { children: React.ReactNode }) {
  return children;
}
