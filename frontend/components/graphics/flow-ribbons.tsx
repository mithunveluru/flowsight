import { useId } from "react";
import { cn } from "@/lib/utils";

/**
 * The house graphic: many streams of money gather, pass one point, and fan out again.
 * Decorative line art. `count` is how many times the bright pulses travel (then they rest).
 */
export function FlowRibbons({
  lines = 11,
  pulses = 3,
  count,
  tone = "section",
  className,
}: {
  lines?: number;
  pulses?: number;
  count?: number;
  // section: the page's accent into aqua; light: white, for the deep surface
  tone?: "section" | "light";
  className?: string;
}) {
  const id = useId();
  const mid = (lines - 1) / 2;
  const paths = Array.from({ length: lines }, (_, i) => {
    const t = i - mid;
    const y0 = 160 + t * (250 / lines);
    const pinch = 160 + t * 3.2;
    const y1 = 160 + t * (330 / lines) + Math.sin(i * 1.7) * 8;
    return `M -20 ${y0.toFixed(1)} C 150 ${y0.toFixed(1)}, 190 ${pinch.toFixed(1)}, 310 ${pinch.toFixed(1)} S 470 ${y1.toFixed(1)}, 640 ${y1.toFixed(1)}`;
  });
  const from = tone === "light" ? "hsl(190 90% 75%)" : "hsl(var(--section-accent, var(--primary)))";
  const to = tone === "light" ? "white" : "hsl(var(--sky))";

  return (
    <svg
      viewBox="0 0 620 320"
      preserveAspectRatio="xMidYMid slice"
      fill="none"
      aria-hidden="true"
      className={cn("pointer-events-none", className)}
    >
      <defs>
        <linearGradient id={id} gradientUnits="userSpaceOnUse" x1="0" y1="0" x2="620" y2="0">
          <stop offset="0" stopColor={from} stopOpacity="0" />
          <stop offset="0.35" stopColor={from} stopOpacity="0.75" />
          <stop offset="1" stopColor={to} stopOpacity="0.7" />
        </linearGradient>
      </defs>
      {paths.map((d, i) => (
        <path key={i} d={d} stroke={`url(#${id})`} strokeWidth={i % 3 === 0 ? 2 : 1.1} opacity={1 - Math.abs(i - mid) / (lines * 0.75)} />
      ))}
      {Array.from({ length: pulses }, (_, i) => (
        <path
          key={`p${i}`}
          d={paths[(i * 4 + 2) % lines]}
          pathLength={1}
          className="fx-stream"
          stroke={to}
          strokeWidth={2.2}
          strokeLinecap="round"
          style={{ "--fx-dur": `${5 + i * 1.3}s`, "--fx-delay": `${i * 900}ms`, ...(count != null && { "--fx-count": count }) } as React.CSSProperties}
        />
      ))}
    </svg>
  );
}
