// Captures the README and website screenshots from the running app, using its built-in sample data.
//   npm run screenshots            (expects the stack from docker compose)
//   APP_URL=http://localhost:3000 npm run screenshots
import { mkdir } from "node:fs/promises";
import path from "node:path";
import { chromium } from "@playwright/test";

const APP = process.env.APP_URL ?? "http://localhost:3007";
const ROOT = path.resolve(import.meta.dirname, "../..");
const DOCS = path.join(ROOT, "docs/screenshots");
const SITE = path.join(ROOT, "frontend/public/screenshots");
const RECEIPT = path.join(ROOT, "frontend/e2e/fixtures/receipt.jpg");
const SIZE = { width: 1440, height: 900 };

// Also used on the landing page, at twice the resolution. A clip leaves out the sidebar.
const CONTENT = { x: 286, y: 156, width: 1128, height: 732 };
const ON_SITE = { "what-if": undefined, "today-mobile": undefined, drains: CONTENT, "receipt-review": CONTENT, subscriptions: CONTENT };

await Promise.all([DOCS, SITE].map((dir) => mkdir(dir, { recursive: true })));
const browser = await chromium.launch();
const context = await browser.newContext({
  baseURL: APP,
  viewport: SIZE,
  deviceScaleFactor: 2,
  locale: "en-IN",
  timezoneId: "Asia/Kolkata",
  colorScheme: "light",
  reducedMotion: "reduce",
});
const page = await context.newPage();

async function shoot(name, target = page) {
  await target.waitForLoadState("networkidle");
  await target.evaluate(() => document.fonts.ready);
  await target.waitForTimeout(1500); // charts and count-ups settle
  await target.screenshot({ path: path.join(DOCS, `${name}.png`), scale: "css" });
  if (name in ON_SITE) {
    await target.screenshot({ path: path.join(SITE, `${name}.jpg`), type: "jpeg", quality: 88, clip: ON_SITE[name] });
  }
  console.log(name);
}

await page.goto("/");
await shoot("landing");
await page.setViewportSize({ width: 1200, height: 630 });
await page.screenshot({ path: path.join(ROOT, "frontend/app/opengraph-image.jpg"), type: "jpeg", quality: 85, scale: "css" });
await page.setViewportSize(SIZE);

await page.goto("/auth/register");
await page.locator("#fullName").fill("Asha Rao");
await page.locator("#email").fill(`screenshots-${Date.now()}@example.com`);
await page.locator("#password").fill(`Shots-${Date.now()}`);
await page.locator("button[type=submit]").click();
await page.waitForURL(/\/dashboard/);
await page.goto("/dashboard/welcome");
await page.getByRole("button", { name: "Use sample data" }).click();
await page.waitForURL(/\/dashboard$/);

for (const [name, url] of [
  ["transactions", "/dashboard/transactions"],
  ["trends", "/dashboard/trends"],
  ["habits", "/dashboard/habits"],
  ["drains", "/dashboard/drains"],
  ["subscriptions", "/dashboard/subscriptions"],
  ["what-if", "/dashboard/what-if"],
  ["reports", "/dashboard/reports"],
]) {
  await page.goto(url);
  await shoot(name);
}

await page.goto("/dashboard/capture/receipt");
await page.locator("input[type=file]").first().setInputFiles(RECEIPT);
await page.waitForURL(/\/dashboard\/receipts\/.+\/review/, { timeout: 90_000 });
await shoot("receipt-review");

const phone = await context.newPage();
await phone.setViewportSize({ width: 390, height: 844 });
await phone.goto("/dashboard");
await shoot("today-mobile", phone);

await browser.close();
