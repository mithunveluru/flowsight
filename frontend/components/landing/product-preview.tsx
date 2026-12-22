"use client";

import { useEffect, useRef } from "react";
import { ArrowUpRight, Check, Receipt, Repeat } from "lucide-react";
import { Logo } from "@/components/layout/logo";

const BARS = [46, 58, 52, 71, 63, 49];
const SHARES = [
  { label: "Groceries", share: 34, color: "var(--chart-1)" },
  { label: "Food", share: 26, color: "var(--chart-2)" },
  { label: "Transport", share: 22, color: "var(--chart-3)" },
  { label: "Shopping", share: 18, color: "var(--chart-4)" },
];
const R = 38;
const C = 2 * Math.PI * R;

/** The product drawn in code on made-up figures. It leans back, then stands up as the page scrolls. */
export function ProductPreview() {
  const stage = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const el = stage.current;
    if (!el || window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    let frame = 0;
    const update = () => {
      frame = 0;
      el.style.setProperty("--p", String(Math.min(window.scrollY / 420, 1)));
    };
    const onScroll = () => {
      if (!frame) frame = requestAnimationFrame(update);
    };
    update();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => {
      window.removeEventListener("scroll", onScroll);
      if (frame) cancelAnimationFrame(frame);
    };
  }, []);

  let start = 0;
  return (
    <div ref={stage} aria-hidden="true" className="lp-stage relative mx-auto max-w-5xl select-none">
      <div className="lp-board glass-bar rounded-lg p-2 sm:p-3">
        <div className="flex items-center justify-between px-2 pb-2 sm:px-3">
          <span className="flex items-center gap-2 text-sm font-medium text-ink">
            <Logo size={20} /> Today
            <span className="glass-well ml-1 rounded-full px-2.5 py-0.5 text-2xs font-normal text-ink-meta">Example data</span>
          </span>
        </div>
        <div className="grid gap-2 sm:grid-cols-5 sm:gap-3">
          <div className="glass rounded-md p-4 sm:col-span-3 sm:p-5">
            <p className="text-xs text-ink-meta">Net cashflow this month</p>
            <p className="mt-1 text-2xl font-medium tabular-nums text-ink sm:text-3xl">₹38,450</p>
            <svg viewBox="0 0 420 130" className="mt-3 w-full" fill="none">
              <defs>
                <linearGradient id="lp-area" x1="0" y1="0" x2="0" y2="1">
                  <stop stopColor="hsl(var(--chart-1))" stopOpacity="0.28" />
                  <stop offset="1" stopColor="hsl(var(--chart-1))" stopOpacity="0" />
                </linearGradient>
              </defs>
              {[20, 60, 100].map((y) => <path key={y} d={`M0 ${y}H420`} stroke="hsl(var(--chart-grid))" />)}
              <path d="M0 98 C50 90 70 62 118 66 S190 96 236 70 320 26 420 22 V130 H0Z" fill="url(#lp-area)" className="lp-fade" />
              <path d="M0 98 C50 90 70 62 118 66 S190 96 236 70 320 26 420 22" pathLength={1} stroke="hsl(var(--chart-1))" strokeWidth="3" strokeLinecap="round" className="lp-draw" />
              <path d="M0 112 C70 104 110 100 160 104 S270 84 420 76" stroke="hsl(var(--chart-3))" strokeWidth="2" strokeDasharray="5 5" className="lp-fade" />
              <circle cx="420" cy="22" r="5" fill="hsl(var(--chart-1))" className="lp-fade" />
            </svg>
          </div>
          <div className="glass hidden rounded-md p-5 sm:col-span-2 sm:block">
            <p className="text-xs text-ink-meta">Where it went</p>
            <div className="mt-3 flex items-center gap-4">
              <svg viewBox="0 0 100 100" className="w-28 shrink-0 -rotate-90" fill="none">
                {SHARES.map((s) => {
                  const len = (s.share / 100) * C - 3;
                  const el = <circle key={s.label} cx="50" cy="50" r={R} stroke={`hsl(${s.color})`} strokeWidth="11" strokeDasharray={`${len} ${C - len}`} strokeDashoffset={-start} />;
                  start += (s.share / 100) * C;
                  return el;
                })}
              </svg>
              <ul className="min-w-0 flex-1 space-y-1.5 text-xs text-ink-body">
                {SHARES.map((s) => (
                  <li key={s.label} className="flex items-center gap-1.5">
                    <span className="h-2 w-2 rounded-full" style={{ background: `hsl(${s.color})` }} />
                    <span className="flex-1 truncate">{s.label}</span>
                    <span className="tabular-nums text-ink-meta">{s.share}%</span>
                  </li>
                ))}
              </ul>
            </div>
            <div className="mt-5 flex h-12 items-end gap-1.5">
              {BARS.map((h, i) => (
                <span key={i} className="lp-bar flex-1 rounded-t-sm bg-gradient-to-t from-primary/40 to-primary" style={{ height: `${h}%`, "--i": i } as React.CSSProperties} />
              ))}
            </div>
          </div>
        </div>
      </div>

      <div className="lp-float glass-pop absolute -left-3 top-[52%] hidden w-52 rounded-md p-4 text-xs lg:-left-28 lg:block" style={{ "--i": 0, "--depth": -46 } as React.CSSProperties}>
        <p className="flex items-center gap-2 text-sm font-medium text-ink"><Receipt className="h-4 w-4 text-primary" strokeWidth={1.75} /> Receipt read</p>
        <dl className="mt-3 space-y-1.5 text-ink-body">
          {[["Shop", "Corner Store"], ["Date", "14 Jun"], ["Total", "₹1,240"]].map(([k, v]) => (
            <div key={k} className="flex justify-between"><dt className="text-ink-meta">{k}</dt><dd>{v}</dd></div>
          ))}
        </dl>
        <p className="mt-3 inline-flex items-center gap-1 rounded-full bg-positive-soft px-2 py-0.5 text-positive"><Check className="h-3 w-3" /> You confirm it</p>
      </div>

      <div className="lp-float glass-pop absolute -right-3 -top-10 hidden w-52 rounded-md p-4 text-xs lg:-right-24 lg:block" style={{ "--i": 1, "--depth": 34 } as React.CSSProperties}>
        <p className="flex items-center gap-2 text-sm font-medium text-ink"><Repeat className="h-4 w-4 text-primary" strokeWidth={1.75} /> Streaming plan</p>
        <div className="mt-3 flex items-end gap-1">
          {[40, 40, 40, 62, 62].map((h, i) => (
            <span key={i} className={`flex-1 rounded-sm ${i > 2 ? "bg-[hsl(var(--chart-2))]" : "bg-band"}`} style={{ height: h / 1.6 }} />
          ))}
        </div>
        <p className="mt-3 inline-flex items-center gap-1 rounded-full bg-caution-soft px-2 py-0.5 text-caution"><ArrowUpRight className="h-3 w-3" /> Price went up</p>
      </div>
    </div>
  );
}
