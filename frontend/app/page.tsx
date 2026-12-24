import Link from "next/link";
import { ArrowRight, Check, FileUp, LineChart, MessageCircleQuestion, Scale, ScrollText, Target } from "lucide-react";
import { FlowRibbons } from "@/components/graphics/flow-ribbons";
import { MobileNav } from "@/components/landing/mobile-nav";
import { PhoneShot, Shot } from "@/components/landing/shot";
import { Logo } from "@/components/layout/logo";
import { Reveal } from "@/components/motion/css-motion";
import { Button } from "@/components/ui/button";
import { TextLink } from "@/components/ui/text-link";
import { cn } from "@/lib/utils";
import drains from "@/public/screenshots/drains.jpg";
import receipt from "@/public/screenshots/receipt-review.jpg";
import subscriptions from "@/public/screenshots/subscriptions.jpg";
import whatIf from "@/public/screenshots/what-if.jpg";
import phone from "@/public/screenshots/today-mobile.jpg";
import "@/components/landing/landing.css";

const SOURCE_URL = "https://github.com/mithunveluru/flowsight";

const navLinks = [
  { label: "Features", href: "#features" },
  { label: "How it works", href: "#how-it-works" },
  { label: "Engineering", href: "#engineering" },
  { label: "Privacy", href: "#security" },
];

const WRAP = "mx-auto w-full max-w-6xl px-4 sm:px-6";
const H2 = "text-ty-section-title sm:text-[2.75rem] sm:leading-[1.1]";
const i = (n: number) => ({ "--i": n }) as React.CSSProperties;

export default function Home() {
  return (
    <div className="min-h-screen overflow-x-clip">
      <a
        href="#main"
        className="sr-only z-[200] rounded-md bg-primary px-3 py-2 text-ty-caption font-medium text-primary-foreground focus:not-sr-only focus:fixed focus:left-3 focus:top-3"
      >
        Skip to content
      </a>
      <header className="sticky top-3 z-40 mx-auto w-full max-w-6xl px-3 sm:px-6">
        <div className="glass-bar flex h-bar items-center justify-between gap-sp-sm rounded-lg pl-4 pr-2 sm:pl-5">
          <Link href="/" className="flex min-h-11 items-center gap-sp-lg text-ty-button text-ink">
            <Logo size={28} />
            FlowSight
          </Link>
          <nav aria-label="Primary" className="hidden items-center gap-1 md:flex">
            {navLinks.map((item) => (
              <a key={item.href} href={item.href} className="rounded-md px-3 py-2 text-ty-nav-link text-ink-nav transition-colors duration-base hover:bg-[var(--glass-well)] hover:text-ink lg:px-4">
                {item.label}
              </a>
            ))}
          </nav>
          <div className="flex items-center gap-1">
            <Button asChild variant="ghost" className="hidden px-3 md:inline-flex">
              <Link href="/auth/login">Sign in</Link>
            </Button>
            <Button asChild>
              <Link href="/auth/register">Get started</Link>
            </Button>
            <MobileNav links={navLinks} />
          </div>
        </div>
      </header>

      <main id="main" tabIndex={-1} className="focus:outline-none">
        <section className="relative isolate px-4 pb-sp-page pt-14 sm:px-6 sm:pt-20">
          <FlowRibbons lines={17} pulses={5} className="absolute inset-x-0 top-72 -z-10 h-[44rem] w-full opacity-60 [mask-image:linear-gradient(transparent,black_30%,black_70%,transparent)]" />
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
              Import a bank statement or scan a receipt. FlowSight finds what repeats, what leaks, and what a big
              purchase would do to the next twelve months.
            </p>
            <div className="lp-rise mt-sp-max flex flex-wrap items-center justify-center gap-sp-xl" style={i(1)}>
              <Button asChild size="lg">
                <Link href="/auth/register">
                  Get started
                  <ArrowRight />
                </Link>
              </Button>
              <Button asChild size="lg" variant="outline">
                <a href="#features">See the product</a>
              </Button>
            </div>
            <p className="lp-rise mt-sp-wide text-ty-caption text-ink-meta" style={i(2)}>
              No bank login. Sample data is one click away.
            </p>
          </div>
          <figure className="lp-shot mx-auto mt-sp-hero max-w-5xl">
            <Shot
              src={whatIf}
              alt="The What-if page: a planned 60,000 rupee phone on the left, its impact and a twelve-month range of outcomes on the right."
              sizes="(max-width: 1072px) 100vw, 1024px"
              priority
              className="hidden sm:block"
            />
            <PhoneShot src={phone} alt="The Today page on a phone, with a greeting and a button to scan a receipt." className="sm:hidden" />
            <figcaption className="mt-sp-wide text-center text-ty-caption text-ink-meta">
              The app itself, running on its built-in sample data. So is every screen below.
            </figcaption>
          </figure>
        </section>

        <section id="features" className={cn(WRAP, "scroll-mt-24 py-sp-page")}>
          <Reveal className="max-w-2xl">
            <h2 className={H2}>See what your statement does not show</h2>
          </Reveal>
          <div className="mt-sp-hero space-y-sp-page">
            {features.map((f, n) => (
              <Reveal key={f.title} yOffset={24} className="grid items-center gap-sp-max lg:grid-cols-12 lg:gap-sp-hero">
                <div className={cn("lg:col-span-7", n % 2 === 1 && "lg:order-2")}>
                  <Shot src={f.image} alt={f.alt} sizes="(max-width: 1023px) 100vw, 640px" />
                </div>
                <div className="lg:col-span-5">
                  <h3 className="text-ty-lead font-medium text-ink">{f.title}</h3>
                  <p className="mt-sp-xl text-ty-body text-ink-lead">{f.description}</p>
                  <ul className="mt-sp-giant space-y-sp-lg">
                    {f.points.map((point) => (
                      <li key={point} className="flex items-start gap-sp-lg text-ty-link text-ink-list">
                        <Check className="mt-1 h-4 w-4 shrink-0 text-primary" strokeWidth={2} aria-hidden="true" />
                        {point}
                      </li>
                    ))}
                  </ul>
                </div>
              </Reveal>
            ))}
          </div>

          <h3 className="mt-sp-page text-ty-lead font-medium text-ink">Also included</h3>
          <ul className="mt-sp-giant grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {more.map((m) => (
              <li key={m.title} className="glass rounded-lg p-6">
                <h4 className="flex items-center gap-sp-lg text-ty-subhead text-ink">
                  <m.icon className="h-5 w-5 shrink-0 text-primary" strokeWidth={1.75} aria-hidden="true" />
                  {m.title}
                </h4>
                <p className="mt-sp-lg text-ty-link text-ink-list">{m.description}</p>
              </li>
            ))}
          </ul>
        </section>

        <section id="how-it-works" className={cn(WRAP, "scroll-mt-24 py-sp-page")}>
          <Reveal className="max-w-2xl">
            <h2 className={H2}>How it works</h2>
          </Reveal>
          <ol className="mt-sp-hero grid gap-4 lg:grid-cols-3">
            {steps.map((step, n) => (
              <Reveal as="li" key={step.title} delay={n * 0.08} yOffset={24}>
                <div className="glass h-full rounded-lg p-7">
                  <span aria-hidden="true" className="icon-tile flex h-11 w-11 items-center justify-center rounded-full text-ty-button">
                    {n + 1}
                  </span>
                  <h3 className="mt-sp-giant text-ty-subhead text-ink">{step.title}</h3>
                  <p className="mt-sp-sm text-ty-link text-ink-list">{step.description}</p>
                </div>
              </Reveal>
            ))}
          </ol>
        </section>

        <section id="engineering" className={cn(WRAP, "scroll-mt-24 py-sp-page")}>
          <Reveal className="max-w-2xl">
            <h2 className={H2}>How it is built</h2>
            <p className="mt-sp-wide text-ty-body text-ink-lead">
              A Next.js web app and a Tauri desktop companion share one Spring Boot API. The models run in a separate
              service that the app can do without.
            </p>
          </Reveal>

          <Reveal yOffset={24} className="glass mt-sp-hero rounded-lg p-6 sm:p-8">
            <h3 className="sr-only">Architecture</h3>
            <ol className="grid gap-4 lg:grid-cols-3">
              {layers.map((layer, n) => (
                <li key={layer.name} className="relative">
                  <div className="glass-well h-full rounded-md p-5">
                    <p className="text-ty-caption text-ink-meta">{layer.name}</p>
                    <ul className="mt-sp-lg space-y-sp-lg">
                      {layer.parts.map(([what, how]) => (
                        <li key={what}>
                          <p className="text-ty-button text-ink">{what}</p>
                          <p className="mt-1 text-ty-caption text-ink-list">{how}</p>
                        </li>
                      ))}
                    </ul>
                  </div>
                  {n < layers.length - 1 && (
                    <span aria-hidden="true" className="glass-pop absolute -bottom-6 left-1/2 z-10 flex h-8 w-8 -translate-x-1/2 items-center justify-center rounded-full text-primary lg:-right-6 lg:bottom-auto lg:left-auto lg:top-1/2 lg:-translate-y-1/2 lg:translate-x-0">
                      <ArrowRight className="h-4 w-4 rotate-90 lg:rotate-0" />
                    </span>
                  )}
                </li>
              ))}
            </ol>
          </Reveal>

          <dl className="mt-sp-hero grid gap-x-sp-hero gap-y-sp-max sm:grid-cols-2">
            {decisions.map((d) => (
              <div key={d.title} className="border-t border-border pt-sp-section">
                <dt className="text-ty-subhead font-medium text-ink">{d.title}</dt>
                <dd className="mt-sp-lg text-ty-link text-ink-list">{d.description}</dd>
              </div>
            ))}
          </dl>
          <p className="mt-sp-max">
            <TextLink href={SOURCE_URL} chevron className="min-h-11">
              Read the source on GitHub
            </TextLink>
          </p>
        </section>

        <section id="security" className={cn(WRAP, "scroll-mt-24 py-sp-page")}>
          <Reveal yOffset={24}>
            <div className="glass-tint grid gap-sp-hero rounded-lg p-7 sm:p-12 lg:grid-cols-2">
              <div>
                <h2 className={H2}>Your data stays yours</h2>
                <p className="mt-sp-wide text-ty-body text-ink-lead">
                  FlowSight only knows what you add. It never connects to a bank, shows no ads, and does not sell your
                  data.
                </p>
                <p className="mt-sp-wide">
                  <TextLink href="/privacy" chevron className="min-h-11">
                    Read the privacy policy
                  </TextLink>
                </p>
              </div>
              <ul className="grid content-center gap-sp-lg">
                {trustPoints.map((point) => (
                  <li key={point} className="flex items-start gap-sp-lg text-ty-link text-ink-list">
                    <Check className="mt-1 h-4 w-4 shrink-0 text-positive" strokeWidth={2} aria-hidden="true" />
                    {point}
                  </li>
                ))}
              </ul>
            </div>
          </Reveal>
        </section>

        <section className={cn(WRAP, "pb-sp-page")}>
          <div className="surface-deep rounded-lg px-6 py-sp-hero text-center sm:px-12 sm:py-sp-page">
            <h2 className={H2}>Try it with sample data first</h2>
            <p className="mx-auto mt-sp-wide max-w-xl text-ty-body">
              Create an account, load three months of made-up transactions, and remove them with one click when you are
              ready for your own.
            </p>
            <Button asChild size="lg" className="mt-sp-max bg-on-primary text-navy hover:!bg-on-primary/90">
              <Link href="/auth/register">
                Create your account
                <ArrowRight />
              </Link>
            </Button>
          </div>
        </section>
      </main>

      <footer className={cn(WRAP, "flex flex-col items-start justify-between gap-sp-wide py-sp-max sm:flex-row sm:items-center")}>
        <div className="flex items-center gap-sp-lg text-ty-button text-ink">
          <Logo />
          FlowSight
        </div>
        <div className="flex flex-wrap items-center gap-x-sp-giant gap-y-sp-sm text-ty-caption">
          <TextLink href={SOURCE_URL}>Source</TextLink>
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
    image: drains,
    alt: "Money drains: potential monthly savings of 9,671 rupees, with frequent small purchases and a subscription price increase listed below.",
    title: "Money drains",
    description: "Four checks look for spending that adds up without being noticed, and put a monthly figure on each.",
    points: [
      "Subscriptions that do the same job",
      "Prices that crept up and stayed up",
      "Small purchases made often",
      "Bank fees and charges",
    ],
  },
  {
    image: receipt,
    alt: "Receipt review: the photo of a receipt beside the merchant, total, currency and date read from it, each marked with how sure the reading is.",
    title: "Receipts you check, not retype",
    description: "The photo is read into a draft. Nothing is saved until you confirm it.",
    points: [
      "Each field shows how sure the reading is",
      "Unclear values are marked for a second look",
      "Photos are deleted soon after you confirm",
    ],
  },
  {
    image: subscriptions,
    alt: "Subscriptions: monthly and yearly totals above a table of recurring charges with their confidence and next expected date.",
    title: "Subscriptions and bills",
    description: "Recurring charges are found in your history, with what they cost a year and when the next one is due.",
    points: [
      "Monthly, weekly and yearly rhythms",
      "Confirm the real ones, dismiss the rest",
      "Every result explains itself under Why?",
    ],
  },
];

const more = [
  { icon: Scale, title: "What-if", description: "Test a purchase, subscription, loan or savings change and see the range of likely outcomes." },
  { icon: LineChart, title: "Trends and habits", description: "Cashflow by month, categories running above average, weekend overspending and lifestyle inflation." },
  { icon: Target, title: "Budgets and goals", description: "Monthly limits by category, and savings targets with the pace needed to reach them." },
  { icon: FileUp, title: "Statement import", description: "CSV exports from your bank, including those that only show a running balance." },
  { icon: ScrollText, title: "Reports", description: "A PDF review, a printable monthly report, a CSV export, and a summary of tax-eligible spending." },
  { icon: MessageCircleQuestion, title: "Ask FlowSight", description: "Plain questions about your own numbers, answered from your records." },
];

const steps = [
  {
    title: "Add your spending",
    description: "Import a CSV statement, scan a receipt, or type a transaction in. Importing the same file twice adds nothing twice.",
  },
  {
    title: "Let it sort and look",
    description: "Transactions are categorized and checked for repeats, drains and habits. Correct one, and it learns your choice.",
  },
  {
    title: "Decide with numbers",
    description: "See what a change would save, or what a purchase would cost you later, before you commit.",
  },
];

const layers: { name: string; parts: [string, string][] }[] = [
  {
    name: "Clients",
    parts: [
      ["Web app", "Next.js 15, React 19, TypeScript, Tailwind CSS"],
      ["Desktop companion", "Tauri 2, sharing the web app's components"],
    ],
  },
  {
    name: "API",
    parts: [
      ["Spring Boot 3.5 on Java 17", "Sign-in, imports, analytics, simulation, PDF reports"],
      ["PostgreSQL", "Schema versioned with Flyway"],
    ],
  },
  {
    name: "Models",
    parts: [
      ["FastAPI on Python 3.12", "Categories, merchants, recurring charges, forecasts"],
      ["Tesseract and OpenCV", "Receipt reading"],
    ],
  },
];

const decisions = [
  {
    title: "Rules behind every model",
    description: "If the model service is slow, down or switched off, a rule-based answer takes its place. Every page keeps working.",
  },
  {
    title: "Accuracy checked on each change",
    description: "An evaluation suite scores receipt reading, categories, recurring charges and forecasts against stored baselines. A drop fails the build.",
  },
  {
    title: "Uncertainty is shown",
    description: "What-if replays your own month-to-month swings 2,000 times and draws the spread, not a single confident line.",
  },
  {
    title: "Sessions that notice theft",
    description: "Refresh tokens work once. If one is ever used again, all of that account's sessions end.",
  },
];

const trustPoints = [
  "No bank connection, and no bank password asked for",
  "Passwords stored only as BCrypt hashes",
  "Receipt photos deleted after 7 days, or 24 hours after you confirm",
  "Export your transactions as CSV at any time",
  "Delete your account and everything in it from Settings",
];
