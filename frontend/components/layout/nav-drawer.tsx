"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { LogOut, Settings } from "lucide-react";
import { useAuthStore } from "@/store/auth";
import { Sheet, SheetContent, SheetTitle } from "@/components/ui/dialog";
import { cn } from "@/lib/utils";
import { Logo } from "./logo";
import { SETTINGS_ITEM, isNavItemActive } from "./nav";
import { NavList } from "./nav-list";
import { useSignOut } from "./use-sign-out";

/** Full navigation for narrow screens: every section and route, the same source as the rail and palette. */
export function NavDrawer({ open, onClose }: { open: boolean; onClose: () => void }) {
  return (
    <Sheet open={open} onOpenChange={(next) => !next && onClose()}>
      <SheetContent
        side="left"
        className="w-[min(82vw,288px)] sm:max-w-none"
      >
        <SheetTitle className="sr-only">Navigation</SheetTitle>
        <DrawerContent onNavigate={onClose} />
      </SheetContent>
    </Sheet>
  );
}

function DrawerContent({ onNavigate }: { onNavigate: () => void }) {
  const pathname = usePathname();
  const user = useAuthStore((s) => s.user);
  const signOut = useSignOut();
  const settingsActive = isNavItemActive(pathname, SETTINGS_ITEM.href);

  return (
    <div className="flex h-full min-h-0 flex-col">
      <div className="flex h-bar shrink-0 items-center gap-2.5 px-5">
        <Logo />
        <span className="text-ty-link font-medium text-ink">FlowSight</span>
      </div>

      <nav aria-label="All pages" className="flex-1 overflow-y-auto px-3 pb-4 pt-2">
        <NavList idPrefix="drawer" onNavigate={onNavigate} />
      </nav>

      <div className="border-t border-border px-3 py-3">
        <Link
          href={SETTINGS_ITEM.href}
          onClick={onNavigate}
          aria-current={settingsActive ? "page" : undefined}
          className={cn("nav-item", settingsActive ? "nav-item-active" : "nav-item-default")}
        >
          <Settings className="h-4 w-4 shrink-0" strokeWidth={1.75} aria-hidden="true" />
          <span className="min-w-0 flex-1">
            <span className="block truncate">{SETTINGS_ITEM.label}</span>
            {user?.email && <span className="block truncate text-xs font-normal text-muted-foreground">{user.email}</span>}
          </span>
        </Link>
        <button type="button" onClick={signOut} className="nav-item nav-item-default w-full">
          <LogOut className="h-4 w-4 shrink-0" strokeWidth={1.75} aria-hidden="true" />
          Sign out
        </button>
      </div>
    </div>
  );
}
