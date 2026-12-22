"use client";

import { usePathname } from "next/navigation";
import { FlowRibbons } from "@/components/graphics/flow-ribbons";
import { cn } from "@/lib/utils";
import { iconForPath } from "./nav";

/** Page header: a tinted glass panel with the section's icon, the h1, a lead, the main actions and the stream art. */
export function TitleRow({
  title,
  description,
  actions,
  className,
}: {
  title: React.ReactNode;
  description?: React.ReactNode;
  actions?: React.ReactNode;
  className?: string;
}) {
  const Icon = iconForPath(usePathname());
  return (
    <header className={cn("glass-tint relative isolate overflow-hidden rounded-lg px-sp-giant py-sp-giant sm:px-sp-max sm:py-7", className)}>
      <FlowRibbons
        count={2}
        className="absolute inset-y-0 right-0 -z-10 h-full w-full opacity-40 [mask-image:linear-gradient(90deg,transparent_30%,black)] sm:w-2/3 sm:opacity-80"
      />
      <div className="flex flex-wrap items-center justify-between gap-x-sp-giant gap-y-sp-wide">
        <div className="flex min-w-0 items-start gap-sp-wide">
          <span
            aria-hidden="true"
            className="icon-tile hidden h-12 w-12 shrink-0 items-center justify-center rounded-md sm:flex"
            style={{ "--tile": "var(--section-accent, var(--primary))" } as React.CSSProperties}
          >
            <Icon className="h-6 w-6" strokeWidth={1.6} />
          </span>
          <div className="min-w-0">
            <h1 className="text-ty-lead font-medium sm:text-ty-section-title">{title}</h1>
            {description && <div className="mt-sp-sm max-w-xl text-ty-caption text-ink-lead sm:text-ty-nav-link">{description}</div>}
          </div>
        </div>
        {actions && <div className="flex flex-wrap items-center gap-sp-sm">{actions}</div>}
      </div>
    </header>
  );
}
