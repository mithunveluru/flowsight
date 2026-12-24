import type { Metadata } from "next";
import { DashboardGate } from "@/components/layout/dashboard-gate";

export const metadata: Metadata = {
  title: { default: "Today", template: "%s - FlowSight" },
};

export default function Layout({ children }: { children: React.ReactNode }) {
  return <DashboardGate>{children}</DashboardGate>;
}
