import Link from "next/link";
import type { ReactNode } from "react";
import { FlowRibbons } from "@/components/graphics/flow-ribbons";
import { Logo } from "@/components/layout/logo";
import { TextLink } from "@/components/ui/text-link";
import { LEGAL } from "./legal-config";

export type LegalSection = { id: string; title: string; body: ReactNode };

export function LegalPage({
  title,
  intro,
  sections,
}: {
  title: string;
  intro: ReactNode;
  sections: LegalSection[];
}) {
  return (
    <div className="mx-auto min-h-screen w-full max-w-6xl scroll-smooth px-3 sm:px-6">
      <header className="sticky top-3 z-40 pt-3">
        <div className="glass-bar flex h-bar items-center justify-between rounded-lg px-4 sm:px-5">
          <Link href="/" className="flex min-h-11 items-center gap-sp-lg text-ty-button text-ink">
            <Logo />
            {LEGAL.product}
          </Link>
          <TextLink href="/" className="flex min-h-11 items-center">
            Back to home
          </TextLink>
        </div>
      </header>

      <div className="glass-tint relative isolate mt-sp-giant overflow-hidden rounded-lg px-6 py-sp-hero sm:px-12">
        <FlowRibbons count={2} className="absolute inset-y-0 right-0 -z-10 h-full w-2/3 opacity-70 [mask-image:linear-gradient(90deg,transparent_30%,black)]" />
        <p className="text-ty-caption text-ink-meta">Legal</p>
        <h1 className="mt-sp-sm text-ty-hero-title text-ink md:text-ty-section-title">{title}</h1>
        <p className="mt-sp-sm text-ty-caption text-ink-meta">Last updated {LEGAL.updated}</p>
      </div>

      <main>
        <div className="glass mt-4 rounded-lg px-6 py-sp-hero sm:px-12">
          <div className="lg:grid lg:grid-cols-[220px_minmax(0,1fr)] lg:gap-sp-page">
            <nav aria-label="Table of contents" className="hidden lg:block">
              <div className="sticky top-28">
                <p className="mb-sp-xl text-ty-caption text-ink">On this page</p>
                <ul className="space-y-sp-xs border-l border-border">
                  {sections.map((s) => (
                    <li key={s.id}>
                      <a
                        href={`#${s.id}`}
                        className="-ml-px block border-l-2 border-transparent py-sp-sm pl-sp-wide text-sm text-ink-meta hover:border-primary hover:text-ink"
                      >
                        {s.title}
                      </a>
                    </li>
                  ))}
                </ul>
              </div>
            </nav>

            <article className="min-w-0 max-w-2xl">
              <div className="text-ty-body text-ink-list">{intro}</div>

              <div className="mt-sp-hero space-y-sp-hero">
                {sections.map((s) => (
                  <section key={s.id} id={s.id} className="scroll-mt-28">
                    <h2 className="text-ty-subhead text-ink">{s.title}</h2>
                    <div className="prose-legal mt-sp-xl space-y-sp-xl text-ty-link text-ink-list [&_a]:text-primary [&_a]:underline [&_li]:pl-1 [&_strong]:font-medium [&_strong]:text-ink [&_ul]:list-disc [&_ul]:space-y-sp-sm [&_ul]:pl-5">
                      {s.body}
                    </div>
                  </section>
                ))}
              </div>
            </article>
          </div>
        </div>
      </main>

      <footer className="py-sp-max">
        <div className="flex flex-wrap items-center gap-x-sp-giant gap-y-sp-sm text-ty-caption">
          <TextLink href="/privacy">Privacy Policy</TextLink>
          <TextLink href="/terms">Terms of Service</TextLink>
          <span className="text-ink-meta">© 2026 {LEGAL.product}</span>
        </div>
      </footer>
    </div>
  );
}
