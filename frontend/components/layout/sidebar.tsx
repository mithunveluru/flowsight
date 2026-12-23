"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";
import { Logo } from "./logo";
import { NavList } from "./nav-list";

/** Floating glass navigation for wide screens. One lit pill slides to the current page. */
export function Sidebar() {
  const pathname = usePathname();
  const ref = useRef<HTMLDivElement>(null);
  const [pill, setPill] = useState<{ y: number; h: number } | null>(null);

  const measure = useCallback(() => {
    const el = ref.current?.querySelector<HTMLElement>('[aria-current="page"]');
    setPill(el && el.offsetHeight > 0 ? { y: el.offsetTop, h: el.offsetHeight } : null);
  }, []);
  useLayoutEffect(measure, [pathname, measure]);
  useEffect(() => {
    if (!ref.current) return;
    const observer = new ResizeObserver(measure);
    observer.observe(ref.current);
    return () => observer.disconnect();
  }, [measure]);

  return (
    <aside className="glass-bar hidden w-sidebar shrink-0 flex-col overflow-hidden rounded-lg lg:flex">
      <Link href="/dashboard" aria-label="FlowSight home" className="mx-3 mt-3 flex h-12 shrink-0 items-center gap-2.5 rounded-md px-3">
        <Logo size={28} />
        <span className="font-[family-name:var(--font-display)] text-lg font-medium text-ink">FlowSight</span>
      </Link>
      <nav aria-label="Main" className="min-h-0 flex-1 overflow-y-auto px-3 pb-4 pt-3 [scrollbar-width:thin]">
        <div ref={ref} className="relative isolate">
          {pill && (
            <span
              aria-hidden="true"
              className="glass-tint absolute inset-x-0 top-0 -z-10 rounded-md transition-transform duration-slow ease-standard"
              style={{ height: pill.h, transform: `translateY(${pill.y}px)` }}
            />
          )}
          <NavList idPrefix="side" />
        </div>
      </nav>
    </aside>
  );
}
