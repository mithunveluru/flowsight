"use client";

import { usePathname } from "next/navigation";
import { cn } from "@/lib/utils";

/** Settles the page section by section on route change. Enter only, so navigation never waits on an exit. */
export function PageTransition({ children, className }: { children: React.ReactNode; className?: string }) {
  const pathname = usePathname();
  return (
    <div key={pathname} className={cn("page-enter", className)}>
      {children}
    </div>
  );
}
