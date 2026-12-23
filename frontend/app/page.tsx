import Link from "next/link";
import { Activity, ArrowRight, Brain, CheckCircle2, LockKeyhole, Receipt, Repeat, Sliders, TrendingDown } from "lucide-react";
import { FlowRibbons } from "@/components/graphics/flow-ribbons";
import { DecisionArt, PatternArt, ReceiptArt, RecoverArt, RecurringArt, SuggestionArt } from "@/components/landing/feature-art";
import { ProductPreview } from "@/components/landing/product-preview";
import { Spotlight } from "@/components/landing/spotlight";
import { Logo } from "@/components/layout/logo";
import { Reveal } from "@/components/motion/css-motion";
import { Button } from "@/components/ui/button";
import { TextLink } from "@/components/ui/text-link";
import { cn } from "@/lib/utils";
import "@/components/landing/landing.css";

const navLinks = [
  { label: "Features", href: "#features" },
  { label: "How it works", href: "#how-it-works" },
  { label: "Security", href: "#security" },
];

const WRAP = "mx-auto w-full max-w-6xl px-4 sm:px-6";
const i = (n: number) => ({ "--i": n }) as React.CSSProperties;

export default function Home() {
  return (
    <div className="min-h-screen overflow-x-clip">
      <header className="sticky top-3 z-40 mx-auto w-full max-w-6xl px-3 sm:px-6">
        <div className="glass-bar flex h-bar items-center justify-between gap-sp-wide rounded-lg pl-4 pr-2 sm:pl-5">
          <Link href="/" className="flex min-h-11 items-center gap-sp-lg text-ty-button text-ink">
            <Logo size={28} />
            FlowSight
          </Link>
          <nav aria-label="Primary" className="hidden items-center gap-1 md:flex">
            {navLinks.map((item) => (
              <a key={item.href} href={item.href} className="rounded-md px-4 py-2 text-ty-nav-link text-ink-nav transition-colors duration-base hover:bg-[var(--glass-well)] hover:text-ink">
                {item.label}
              </a>
            ))}
          </nav>
          <div className="flex items-center gap-1">
            <Button asChild variant="ghost" className="px-3">
              <Link href="/auth/login">Sign in</Link>
            </Button>
            <Button asChild>
              <Link href="/auth/register">Get started</Link>
            </Button>
          </div>
        </div>
      </header>

      <main>
        <section className="relative isolate px-4 pb-sp-page pt-14 sm:px-6 sm:pt-20">
          <FlowRibbons lines={17} pulses={5} className="absolute inset-x-0 top-24 -z-10 h-[44rem] w-full opacity-60 [mask-image:linear-gradient(transparent,black_30%,black_70%,transparent)]" />
          <div className="mx-auto max-w-4xl text-center">
            <h1 className="text-ty-hero-title font-medium sm:text-ty-display md:text-[4.25rem] md:leading-[1.04]">
              <span className="lp-line" style={i(0)}>
                <span>Understand the decisions</span>
              </span>
              <span className="lp-line" style={i(1)}>
                <span>behind your finances.</span>
              </span>
            </h1>
            <p className="lp-rise mx-auto mt-sp-giant max-w-2xl text-ty-body text-ink-lead sm:text-ty-body-lg" style={i(0)}>
              FlowSight turns everyday financial activity into a clearer picture: the leaks worth recovering, the
              consequences of the next decision, and the patterns your bank statement does not show.
            </p>
            <div className="lp-rise mt-sp-max flex flex-wrap items-center justify-center gap-sp-xl" style={i(1)}>
              <Button asChild size="lg">
                <Link href="/auth/register">
                  Get started
                  <ArrowRight />
                </Link>
              </Button>
              <Button asChild size="lg" variant="outline">
                <a href="#how-it-works">See how it works</a>
              </Button>
            </div>
          </div>
          <div className="mt-sp-page">
            <ProductPreview />
          </div>
        </section>

        <section id="features" className={cn(WRAP, "scroll-mt-24 py-sp-page")}>
          <Reveal className="mx-auto max-w-2xl text-center">
            <h2 className="text-ty-section-title sm:text-[2.75rem] sm:leading-[1.1]">A clearer layer on top of your finances</h2>
            <p className="mt-sp-wide text-ty-body-lg text-ink-lead">
              From everyday spending to a picture you can act on, in one place.
            </p>
          </Reveal>
          <Spotlight>
            <ul className="mt-sp-hero grid gap-4 sm:grid-cols-2 lg:grid-cols-6">
              {features.map((f, n) => (
                <Reveal as="li" key={f.title} delay={(n % 2) * 0.08} yOffset={24} className={f.span}>
                  <div className="glass glass-lift spot flex h-full flex-col gap-sp-max rounded-lg p-6 sm:p-7">
                    <div className="flex min-h-32 flex-1 flex-col justify-center">
                      <f.art />
                    </div>
                    <div>
                      <h3 className="flex items-center gap-sp-lg text-ty-subhead text-ink">
                        <f.icon className="h-5 w-5 shrink-0 text-primary" strokeWidth={1.75} aria-hidden="true" />
                        {f.title}
                      </h3>
                      <p className="mt-sp-sm text-ty-link text-ink-list">{f.description}</p>
                    </div>
                  </div>
                </Reveal>
              ))}
            </ul>
          </Spotlight>
        </section>

        <section id="how-it-works" className={cn(WRAP, "scroll-mt-24 py-sp-page")}>
          <div className="grid gap-sp-hero lg:grid-cols-[1fr_1.35fr]">
            <Reveal className="lg:sticky lg:top-32 lg:self-start">
              <h2 className="text-ty-section-title sm:text-[2.75rem] sm:leading-[1.1]">From data to decisions in minutes</h2>
              <p className="mt-sp-wide text-ty-body-lg text-ink-lead">Three steps to a clearer view of your finances.</p>
            </Reveal>
            <ol className="relative space-y-4">
              <span aria-hidden="true" className="absolute bottom-16 left-[3.25rem] top-16 w-px bg-gradient-to-b from-primary via-sky to-transparent" />
              {steps.map((step, n) => (
                <Reveal as="li" key={step.title} delay={n * 0.08} yOffset={24}>
                  <div className="glass relative flex items-start gap-sp-giant rounded-lg p-7">
                    <span aria-hidden="true" className="glass-pop flex h-12 w-12 shrink-0 items-center justify-center rounded-full text-ty-subhead text-primary">
                      {n + 1}
                    </span>
                    <div>
                      <h3 className="text-ty-subhead text-ink">{step.title}</h3>
                      <p className="mt-sp-sm text-ty-link text-ink-list">{step.description}</p>
                    </div>
                  </div>
                </Reveal>
              ))}
            </ol>
          </div>
        </section>

        <section id="security" className={cn(WRAP, "scroll-mt-24 py-sp-page")}>
          <Reveal yOffset={24}>
            <div className="glass-tint grid gap-sp-hero rounded-lg p-7 sm:p-12 lg:grid-cols-2">
              <div>
                <span aria-hidden="true" className="state-orb icon-tile relative m-5 flex h-20 w-20 items-center justify-center rounded-full">
                  <LockKeyhole className="h-8 w-8" strokeWidth={1.5} />
                </span>
                <h2 className="mt-sp-max text-ty-section-title sm:text-[2.75rem] sm:leading-[1.1]">Built around your privacy</h2>
                <p className="mt-sp-wide text-ty-body text-ink-lead">
                  FlowSight is private by design. We never ask for your banking login, never connect directly to your bank,
                  and never share or sell your data.
                </p>
              </div>
              <ul className="grid content-center gap-3">
                {trustPoints.map((point) => (
                  <li key={point} className="glass flex items-start gap-sp-lg rounded-md px-4 py-3 text-ty-nav-link text-ink-list">
                    <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-positive" strokeWidth={1.75} aria-hidden="true" />
                    {point}
                  </li>
                ))}
              </ul>
            </div>
          </Reveal>
        </section>

        <section className={cn(WRAP, "py-sp-page")}>
          <Reveal yOffset={24}>
            <div className="surface-deep relative isolate overflow-hidden rounded-lg px-6 py-sp-page text-center sm:px-12">
              <FlowRibbons tone="light" lines={15} pulses={4} className="absolute inset-0 -z-10 h-full w-full opacity-40" />
              <h2 className="text-ty-section-title sm:text-[2.75rem] sm:leading-[1.1]">Ready to see your finances clearly?</h2>
              <p className="mt-sp-wide text-ty-body-lg">Start free. No credit card needed.</p>
              <Button asChild size="lg" className="mt-sp-max bg-on-primary text-navy hover:!bg-on-primary/90">
                <Link href="/auth/register">
                  Create your account
                  <ArrowRight />
                </Link>
              </Button>
            </div>
          </Reveal>
        </section>
      </main>

      <footer className={cn(WRAP, "flex flex-col items-start justify-between gap-sp-wide py-sp-max sm:flex-row sm:items-center")}>
        <div className="flex items-center gap-sp-lg text-ty-button text-ink">
          <Logo />
          FlowSight
        </div>
        <div className="flex flex-wrap items-center gap-x-sp-giant gap-y-sp-sm text-ty-caption">
          <TextLink href="/privacy">Privacy Policy</TextLink>
          <TextLink href="/terms">Terms of Service</TextLink>
          <span className="text-ink-meta">© 2026 FlowSight</span>
        </div>
      </footer>
    </div>
  );
}

const features = [
  {
    icon: Activity,
    art: PatternArt,
    span: "lg:col-span-2",
    title: "Spending patterns",
    description:
      "Late-night splurges, weekend overruns, and lifestyle creep, spotted before they add up.",
  },
  {
    icon: TrendingDown,
    art: RecoverArt,
    span: "lg:col-span-4",
    title: "Money worth recovering",
    description:
      "Duplicate subscriptions, creeping prices, small daily habits, and fees, with how much you would save by fixing each.",
  },
  {
    icon: Sliders,
    art: DecisionArt,
    span: "lg:col-span-3",
    title: "Decisions, before you make them",
    description:
      "See the real cost of a big purchase: the monthly hit, how much it delays your savings, and how much breathing room you would give up.",
  },
  {
    icon: Receipt,
    art: ReceiptArt,
    span: "lg:col-span-3",
    title: "Receipts in a tap",
    description:
      "Snap a photo and we pull out the merchant, amount, and date. Check it over, then save it to your records.",
  },
  {
    icon: Repeat,
    art: RecurringArt,
    span: "lg:col-span-2",
    title: "Subscriptions and bills",
    description:
      "Every recurring charge in one place, so price hikes and forgotten free trials never slip past you.",
  },
  {
    icon: Brain,
    art: SuggestionArt,
    span: "lg:col-span-4",
    title: "Suggestions made for you",
    description:
      "Practical tips grounded in how you actually spend and what you are saving toward, never generic advice.",
  },
];

const steps = [
  {
    title: "Add your spending",
    description: "Upload a bank statement, type in a transaction, or snap a receipt. We tidy up the rest.",
  },
  {
    title: "We make sense of it",
    description: "We sort every transaction, spot your patterns, and find the money worth recovering.",
  },
  {
    title: "Act on what matters",
    description: "See what you can save, try out a decision before you commit, and follow tips ranked by impact.",
  },
];

const trustPoints = [
  "Your sign-in stays protected with short-lived, secure sessions",
  "Passwords are encrypted, never stored as plain text",
  "We never connect directly to your bank",
  "Your data is never shared or sold",
  "Everything you enter is checked before it is saved",
  "You only ever see your own information",
];
