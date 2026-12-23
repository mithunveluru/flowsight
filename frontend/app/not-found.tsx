import Link from "next/link";
import { FlowRibbons } from "@/components/graphics/flow-ribbons";
import { Logo } from "@/components/layout/logo";
import { Button } from "@/components/ui/button";
import "@/components/landing/landing.css";

export default function NotFound() {
  return (
    <div className="relative isolate flex min-h-screen flex-col overflow-hidden px-4 sm:px-6">
      <FlowRibbons lines={15} className="absolute inset-0 -z-10 h-full w-full opacity-50" />
      <Link href="/" className="mx-auto flex min-h-bar w-full max-w-6xl items-center gap-sp-lg text-ty-button text-ink">
        <Logo size={28} />
        FlowSight
      </Link>
      <main className="flex flex-1 items-center justify-center pb-sp-page">
        <div className="glass-bar lp-rise w-full max-w-xl rounded-lg p-8 text-center sm:p-12">
          <h1 className="text-ty-hero-title">This page is not here.</h1>
          <p className="mt-sp-wide text-ty-body text-ink-lead">The link may be out of date, or the address mistyped.</p>
          <div className="mt-sp-max flex flex-wrap justify-center gap-sp-xl">
            <Button asChild>
              <Link href="/">Back to home</Link>
            </Button>
            <Button asChild variant="outline">
              <Link href="/dashboard">Open dashboard</Link>
            </Button>
          </div>
        </div>
      </main>
    </div>
  );
}
