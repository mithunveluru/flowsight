"use client";

import * as React from "react";
import { AlertTriangle } from "lucide-react";
import { cn } from "@/lib/utils";

/** Glass tile. `tint` is the lit one for a page's headline figures; `well` sits inside another tile. */
export function Surface({
  as: Comp = "div",
  tone = "plain",
  className,
  ...props
}: React.HTMLAttributes<HTMLElement> & { as?: "div" | "section" | "article" | "li"; tone?: "plain" | "tint" | "well" }) {
  return (
    <Comp
      className={cn(
        "p-sp-giant",
        tone === "plain" && "glass rounded-lg",
        tone === "tint" && "glass-tint rounded-lg",
        tone === "well" && "glass-well rounded-md",
        className
      )}
      {...props}
    />
  );
}

export function SectionHead({
  title,
  lead,
  action,
  count,
  as: Heading = "h2",
  className,
}: {
  title: React.ReactNode;
  lead?: React.ReactNode;
  action?: React.ReactNode;
  count?: number;
  as?: "h2" | "h3";
  className?: string;
}) {
  return (
    <div className={cn("mb-sp-giant flex flex-wrap items-end justify-between gap-sp-xl", className)}>
      <div className="min-w-0">
        <Heading className="text-ty-subhead text-ink">
          {title}
          {count != null && <span className="ml-sp-sm text-ty-link font-normal text-ink-meta">{count}</span>}
        </Heading>
        {lead && <p className="mt-sp-xs max-w-prose text-sm text-ink-meta">{lead}</p>}
      </div>
      {action}
    </div>
  );
}

/** Label over a figure. The figure is the only large type on a tile. */
export function Stat({
  label,
  children,
  hint,
  large,
  className,
}: {
  label: React.ReactNode;
  children: React.ReactNode;
  hint?: React.ReactNode;
  large?: boolean;
  className?: string;
}) {
  return (
    <div className={cn("min-w-0", className)}>
      <p className="text-sm text-ink-meta">{label}</p>
      <p className={cn("mt-sp-xs tabular-nums text-ink", large ? "text-ty-section-title" : "text-ty-lead")}>{children}</p>
      {hint && <p className="mt-sp-xs text-xs text-ink-meta">{hint}</p>}
    </div>
  );
}

/** Inline alert: icon plus text, never colour alone. */
export function Alert({ children, className }: { children: React.ReactNode; className?: string }) {
  return (
    <p
      role="alert"
      className={cn("flex items-start gap-sp-sm rounded-md bg-warning-soft p-sp-xl text-sm text-warning", className)}
    >
      <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
      <span>{children}</span>
    </p>
  );
}

export const rupeeFull = (v: number) => `₹${Math.round(Number(v)).toLocaleString("en-IN")}`;
