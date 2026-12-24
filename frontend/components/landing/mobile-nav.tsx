"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { Menu, X } from "lucide-react";
import { Button } from "@/components/ui/button";

const ITEM = "flex min-h-11 items-center rounded-md px-4 text-ty-link text-ink-nav hover:bg-[var(--glass-well)] hover:text-ink";

/** The section links and sign-in, behind a button on narrow screens. */
export function MobileNav({ links }: { links: { label: string; href: string }[] }) {
  const [open, setOpen] = useState(false);
  const root = useRef<HTMLDivElement>(null);
  const toggle = useRef<HTMLButtonElement>(null);
  const close = () => setOpen(false);

  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== "Escape") return;
      setOpen(false);
      toggle.current?.focus();
    };
    const onPointer = (e: PointerEvent) => {
      if (!root.current?.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener("keydown", onKey);
    document.addEventListener("pointerdown", onPointer);
    return () => {
      document.removeEventListener("keydown", onKey);
      document.removeEventListener("pointerdown", onPointer);
    };
  }, [open]);

  return (
    <div ref={root} className="md:hidden">
      <Button
        ref={toggle}
        variant="ghost"
        size="icon"
        aria-label={open ? "Close menu" : "Open menu"}
        aria-expanded={open}
        aria-controls="landing-menu"
        onClick={() => setOpen((v) => !v)}
      >
        {open ? <X aria-hidden="true" /> : <Menu aria-hidden="true" />}
      </Button>
      <nav id="landing-menu" aria-label="Menu" hidden={!open} className="glass-pop absolute inset-x-3 top-full !bg-canvas mt-2 rounded-lg p-2 sm:inset-x-6">
        {links.map((l) => (
          <a key={l.href} href={l.href} onClick={close} className={ITEM}>
            {l.label}
          </a>
        ))}
        <Link href="/auth/login" className={ITEM}>
          Sign in
        </Link>
      </nav>
    </div>
  );
}
