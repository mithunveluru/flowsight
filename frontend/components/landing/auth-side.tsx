import Link from "next/link";
import { Receipt, Repeat, Sliders } from "lucide-react";
import { FlowRibbons } from "@/components/graphics/flow-ribbons";
import { Logo } from "@/components/layout/logo";
import "./landing.css";

const points = [
  { icon: Repeat, text: "Find recurring charges and price rises" },
  { icon: Receipt, text: "Turn a receipt photo into a draft you review" },
  { icon: Sliders, text: "Test a big purchase before you make it" },
];

/** Deep-water panel beside the sign-in card; only the logo stays on narrow screens. */
export function AuthSide() {
  return (
    <aside className="lg:p-3">
      <div className="relative isolate flex flex-col justify-between overflow-hidden px-4 pt-sp-giant sm:px-6 lg:h-full lg:min-h-[calc(100dvh-1.5rem)] lg:rounded-lg lg:p-12 lg:text-on-primary">
        <div aria-hidden="true" className="surface-deep absolute inset-0 -z-20 hidden lg:block" />
        <FlowRibbons tone="light" lines={15} pulses={4} className="absolute inset-x-0 top-[8%] -z-10 hidden h-[62%] w-full opacity-70 lg:block" />
        <Link href="/" className="flex min-h-11 w-fit items-center gap-sp-lg text-ty-button text-ink lg:text-on-primary">
          <Logo size={28} />
          FlowSight
        </Link>
        <div className="hidden lg:block">
          <p className="max-w-md font-[family-name:var(--font-display)] text-ty-hero-title tracking-tight">Understand the decisions behind your finances.</p>
          <ul className="mt-sp-max space-y-sp-lg">
            {points.map(({ icon: Icon, text }, i) => (
              <li
                key={text}
                className="lp-rise flex w-fit items-center gap-sp-xl rounded-full border border-on-primary/15 bg-on-primary/10 py-2 pl-3 pr-5 text-ty-nav-link"
                style={{ "--i": i } as React.CSSProperties}
              >
                <Icon className="h-4 w-4 shrink-0 text-sky" strokeWidth={1.75} aria-hidden="true" />
                {text}
              </li>
            ))}
          </ul>
          <p className="mt-sp-max text-ty-caption text-on-primary/85">Private by design. We never connect to your bank.</p>
        </div>
      </div>
    </aside>
  );
}
