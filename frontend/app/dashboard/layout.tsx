"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { useAuthStore } from "@/store/auth";
import { Shell } from "@/components/layout/shell";

export default function DashboardLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  const { isAuthenticated } = useAuthStore();
  const router = useRouter();

  // wait for Zustand persist hydration before checking auth (avoids a flash-redirect)
  const [hydrated, setHydrated] = useState(false);

  useEffect(() => {
    setHydrated(true);
  }, []);

  useEffect(() => {
    if (hydrated && !isAuthenticated) {
      router.replace("/auth/login");
    }
  }, [hydrated, isAuthenticated, router]);

  if (!hydrated) {
    return <DashboardSkeleton />;
  }

  if (!isAuthenticated) {
    return null;
  }

  return <Shell>{children}</Shell>;
}

function DashboardSkeleton() {
  return (
    <div className="flex h-dvh gap-3 p-2 lg:p-3">
      <div className="glass hidden w-sidebar rounded-lg lg:block" />
      <div className="flex-1">
        <div className="glass h-bar rounded-lg" />
        <div className="skeleton my-6 h-28 rounded-lg" />
        <div className="grid gap-4 md:grid-cols-3">
          {[1, 2, 3].map((i) => (
            <div key={i} className="skeleton h-28 rounded-lg" />
          ))}
        </div>
      </div>
    </div>
  );
}
