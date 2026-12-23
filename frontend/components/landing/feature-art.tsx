// Small scenes for the feature cards. Decorative: each one draws what the copy beside it says.
import { Check, X } from "lucide-react";

const HEAT = [1, 1, 2, 1, 3, 4, 4, 1, 2, 1, 2, 3, 5, 4, 0, 1, 1, 1, 4, 5, 3, 1, 0, 1, 2, 2, 4, 5];

export function PatternArt() {
  return (
    <div className="grid grid-cols-7 gap-1.5" aria-hidden="true">
      {HEAT.map((v, i) => (
        <span key={i} className="fa-pop h-7 rounded-sm bg-primary" style={{ opacity: 0.08 + v * 0.17, "--i": (i % 7) + Math.floor(i / 7) } as React.CSSProperties} />
      ))}
    </div>
  );
}

export function RecoverArt() {
  const rows = [["Video plan", true], ["Second video plan", false], ["Gym", true]] as const;
  return (
    <ul className="space-y-2" aria-hidden="true">
      {rows.map(([name, keep]) => (
        <li key={name} className={`glass-well flex items-center gap-2.5 rounded-md px-3 py-2 text-sm ${keep ? "text-ink-body" : "fa-slide text-ink-meta line-through"}`}>
          <span className={`flex h-5 w-5 items-center justify-center rounded-full ${keep ? "bg-band-blue text-primary" : "bg-caution-soft text-caution"}`}>
            {keep ? <Check className="h-3 w-3" strokeWidth={2.5} /> : <X className="h-3 w-3" strokeWidth={2.5} />}
          </span>
          {name}
        </li>
      ))}
    </ul>
  );
}

export function DecisionArt() {
  return (
    <svg viewBox="0 0 360 130" className="w-full" fill="none" aria-hidden="true">
      <path d="M120 78 C190 70 250 34 350 10 L350 62 C260 72 200 80 120 78Z" fill="hsl(var(--chart-1))" opacity="0.14" />
      <path d="M120 78 C190 84 250 92 350 84 L350 124 C250 118 190 96 120 78Z" fill="hsl(var(--chart-2))" opacity="0.16" />
      <path d="M10 104 C50 96 80 82 120 78" stroke="hsl(var(--ink-meta))" strokeWidth="3" strokeLinecap="round" />
      <path d="M120 78 C190 74 250 52 350 34" pathLength={1} className="fa-draw" stroke="hsl(var(--chart-1))" strokeWidth="3" strokeLinecap="round" />
      <path d="M120 78 C190 88 250 104 350 104" pathLength={1} className="fa-draw" stroke="hsl(var(--chart-2))" strokeWidth="3" strokeLinecap="round" />
      <circle cx="120" cy="78" r="7" fill="hsl(var(--page))" stroke="hsl(var(--primary))" strokeWidth="3" />
    </svg>
  );
}

export function ReceiptArt() {
  return (
    <div className="flex items-center gap-4" aria-hidden="true">
      <div className="relative w-24 shrink-0 overflow-hidden rounded-sm border border-[var(--glass-rule)] bg-canvas p-3">
        {[70, 100, 85, 100, 55].map((w, i) => <span key={i} className="mb-2 block h-1.5 rounded-full bg-band" style={{ width: `${w}%` }} />)}
        <span className="block h-2 w-3/4 rounded-full bg-primary/60" />
        <span className="fa-scan absolute inset-x-0 top-0 h-10 border-b-2 border-primary bg-gradient-to-b from-transparent to-primary/20" />
      </div>
      <div className="flex min-w-0 flex-1 flex-col items-start gap-2 text-xs text-ink-body">
        {["Merchant", "Amount", "Date"].map((f, i) => (
          <span key={f} className="fa-pop glass-well inline-flex items-center gap-1.5 rounded-full px-2.5 py-1" style={{ "--i": i * 3 } as React.CSSProperties}>
            <Check className="h-3 w-3 text-positive" strokeWidth={2.5} /> {f}
          </span>
        ))}
      </div>
    </div>
  );
}

export function RecurringArt() {
  return (
    <svg viewBox="0 0 300 120" className="w-full" fill="none" aria-hidden="true">
      <path d="M10 82 H160 V48 H290" pathLength={1} className="fa-draw" stroke="hsl(var(--chart-6))" strokeWidth="3" strokeLinejoin="round" strokeLinecap="round" />
      {[25, 70, 115, 160, 205, 250].map((x, i) => (
        <circle key={x} cx={x} cy={i > 2 ? 48 : 82} r="7" fill="hsl(var(--page))" stroke="hsl(var(--chart-6))" strokeWidth="3" className="fa-pop" style={{ "--i": i } as React.CSSProperties} />
      ))}
      <path d="M10 108 H290" stroke="hsl(var(--chart-grid))" />
    </svg>
  );
}

export function SuggestionArt() {
  return (
    <div className="space-y-2.5" aria-hidden="true">
      {[86, 58, 34].map((w, i) => (
        <div key={w} className="glass-well flex items-center gap-3 rounded-md px-3 py-2.5">
          <span className="icon-tile flex h-6 w-6 items-center justify-center rounded-full text-xs font-medium">{i + 1}</span>
          <span className="h-2 flex-1 overflow-hidden rounded-full bg-band">
            <span className="fa-grow block h-full rounded-full bg-gradient-to-r from-primary to-[hsl(var(--chart-3))]" style={{ width: `${w}%`, "--i": i } as React.CSSProperties} />
          </span>
        </div>
      ))}
    </div>
  );
}
