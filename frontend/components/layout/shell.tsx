"use client";

import { useEffect, useState } from "react";
import { usePathname } from "next/navigation";
import { PageTransition } from "@/components/motion/page-transition";
import { CommandMenu } from "./command-menu";
import { GlobalBar } from "./global-bar";
import { NavDrawer } from "./nav-drawer";
import { Sidebar } from "./sidebar";
import { TabRail } from "./tab-rail";
import { SampleDataBanner } from "./sample-data-banner";
import { accentForPath, locate } from "./nav";
import { AssistantProvider, useAssistant } from "@/components/assistant/assistant-context";
import { AssistantPanel } from "@/components/assistant/assistant-panel";

export function Shell({ children }: { children: React.ReactNode }) {
  return (
    <AssistantProvider>
      <ShellFrame>{children}</ShellFrame>
    </AssistantProvider>
  );
}

function ShellFrame({ children }: { children: React.ReactNode }) {
  const assistant = useAssistant();
  const pathname = usePathname();
  const [navOpen, setNavOpen] = useState(false);
  const [commandOpen, setCommandOpen] = useState(false);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") {
        e.preventDefault();
        setCommandOpen((v) => !v);
      } else if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "j") {
        e.preventDefault();
        assistant.toggle();
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [assistant]);

  // the pages are client components and cannot export a title of their own
  useEffect(() => {
    const label = locate(pathname)?.label;
    if (!label) return;
    const before = document.title;
    document.title = `${label} - FlowSight`;
    return () => {
      document.title = before;
    };
  }, [pathname]);

  return (
    <div
      className="flex h-dvh overflow-hidden lg:gap-3 lg:p-3"
      style={{ ["--section-accent" as string]: accentForPath(pathname) }}
    >
      <a
        href="#main-content"
        className="sr-only z-[200] rounded-md bg-primary px-3 py-2 text-ty-caption font-medium text-primary-foreground focus:not-sr-only focus:fixed focus:left-3 focus:top-3"
      >
        Skip to content
      </a>
      <NavDrawer open={navOpen} onClose={() => setNavOpen(false)} />
      <CommandMenu open={commandOpen} onClose={() => setCommandOpen(false)} />
      <Sidebar />

      {/* The page scrolls under the floating bar, so the bar lives inside the scroll area. */}
      <div className="min-w-0 flex-1 overflow-y-auto scroll-pt-28 lg:scroll-pt-24 lg:rounded-lg">
        <div className="sticky top-0 z-30 space-y-2 p-2 sm:px-4 lg:p-0">
          <GlobalBar
            onOpenNav={() => setNavOpen(true)}
            onOpenSearch={() => setCommandOpen(true)}
            onOpenAssistant={assistant.toggle}
            assistantOpen={assistant.open}
          />
          <TabRail />
        </div>
        <main id="main-content" tabIndex={-1} className="mx-auto w-full max-w-6xl px-4 pb-16 pt-4 focus:outline-none sm:px-6 lg:pt-6">
          <SampleDataBanner />
          <PageTransition>{children}</PageTransition>
        </main>
      </div>
      <AssistantPanel />
    </div>
  );
}
