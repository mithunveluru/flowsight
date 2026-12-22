"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { RECENT_RECEIPTS_SIZE, useRecentReceipts } from "@/features/receipts/hooks";
import { countDrafts } from "@/features/today/logic";
import { cn } from "@/lib/utils";
import { RECEIPT_INBOX_HREF, isNavItemActive, navSections } from "./nav";

/** Every section and page. The sidebar and the drawer both render this list. */
export function NavList({ idPrefix, onNavigate }: { idPrefix: string; onNavigate?: () => void }) {
  const pathname = usePathname();
  const receipts = useRecentReceipts();
  const drafts = receipts.data ? countDrafts(receipts.data.content) : 0;

  return navSections.map((group) => {
    const headingId = group.section ? `${idPrefix}-${group.section.toLowerCase()}` : undefined;
    return (
      <div key={group.section ?? "home"} className="mb-5 last:mb-0">
        {group.section && (
          <h2 id={headingId} className="nav-section-label">
            {group.section}
          </h2>
        )}
        <ul className="space-y-px" aria-labelledby={headingId}>
          {group.items.map((item) => {
            const active = isNavItemActive(pathname, item.href);
            const badge = item.href === RECEIPT_INBOX_HREF && drafts > 0 ? drafts : null;
            return (
              <li key={item.href}>
                <Link
                  href={item.href}
                  onClick={onNavigate}
                  aria-current={active ? "page" : undefined}
                  className={cn("nav-item", active ? "nav-item-active" : "nav-item-default")}
                >
                  <item.icon className="h-4 w-4 shrink-0" strokeWidth={1.75} aria-hidden="true" />
                  <span className="flex-1 truncate">{item.label}</span>
                  {badge != null && (
                    <span className="ml-auto rounded-sm bg-band-blue px-1.5 text-xs font-medium tabular-nums text-primary">
                      {badge >= RECENT_RECEIPTS_SIZE ? `${RECENT_RECEIPTS_SIZE}+` : badge}
                      <span className="sr-only"> {badge === 1 ? "draft" : "drafts"} awaiting review</span>
                    </span>
                  )}
                </Link>
              </li>
            );
          })}
        </ul>
      </div>
    );
  });
}
