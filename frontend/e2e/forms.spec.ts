import { expect, test } from "@playwright/test";
import { PASSWORD, register, uniqueEmail } from "./helpers";

test.use({ viewport: { width: 375, height: 812 } });

test("budget form checks the limit, then saves", async ({ page }) => {
  await register(page, uniqueEmail("budget"));
  await page.goto("/dashboard/budgets");
  await page.getByRole("button", { name: /budget/i }).first().click();
  const form = page.locator("form");
  const limit = form.getByLabel("Monthly limit");
  const save = form.locator("button[type=submit]");

  await save.click();
  await expect(limit).toHaveAttribute("aria-invalid", "true");
  await limit.fill("2500");
  await save.click();
  await expect(form).toHaveCount(0);
  await expect(page.getByText(/2,500/).first()).toBeVisible();
});

test("goal and contribution forms check their amounts, then save", async ({ page }) => {
  await register(page, uniqueEmail("goal"));
  await page.goto("/dashboard/goals");
  await page.getByRole("button", { name: /goal/i }).first().click();
  const form = page.locator("form");
  const save = form.locator("button[type=submit]");

  await save.click();
  await expect(form.getByLabel("Goal name")).toHaveAttribute("aria-invalid", "true");
  await expect(form.getByLabel("Target amount")).toHaveAttribute("aria-invalid", "true");
  await form.getByLabel("Goal name").fill("New laptop");
  await form.getByLabel("Target amount").fill("50000");
  await form.getByLabel("Target date").fill(new Date(Date.now() + 200 * 86_400_000).toISOString().slice(0, 10));
  await save.click();
  await expect(form).toHaveCount(0);
  await expect(page.getByText("New laptop").first()).toBeVisible();

  await page.getByRole("button", { name: "Contribute" }).click();
  await save.click();
  await expect(form.getByLabel("Amount")).toHaveAttribute("aria-invalid", "true");
  await form.getByLabel("Amount").fill("1200");
  await save.click();
  await expect(page.getByText(/1,200/).first()).toBeVisible();
});

test("delete the account from settings", async ({ page }) => {
  const email = uniqueEmail("delete");
  await register(page, email);
  await page.goto("/dashboard/settings");
  await page.getByRole("button", { name: "Delete account" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByLabel("Password").fill("Wrong-pass-1");
  await dialog.getByRole("button", { name: "Delete everything" }).click();
  await expect(dialog.getByText("That password is not correct.")).toBeVisible();
  await dialog.getByLabel("Password").fill(PASSWORD);
  await dialog.getByRole("button", { name: "Delete everything" }).click();
  await page.waitForURL((url) => !url.pathname.startsWith("/dashboard"));

  await page.goto("/auth/login");
  await page.locator("#email").fill(email);
  await page.locator("#password").fill(PASSWORD);
  await page.locator("button[type=submit]").click();
  await expect(page.getByText(/invalid|incorrect/i).first()).toBeVisible();
});

for (const width of [320, 375]) {
  test(`pages do not scroll sideways at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 800 });
    for (const path of ["/", "/auth/login", "/auth/register", "/privacy"]) {
      await page.goto(path);
      expect(await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth), path).toBeLessThanOrEqual(0);
    }
    await register(page, uniqueEmail("narrow"));
    for (const path of ["", "/transactions", "/budgets", "/goals", "/trends", "/habits", "/receipts", "/what-if",
      "/subscriptions", "/reports", "/settings", "/capture/import"]) {
      await page.goto(`/dashboard${path}`);
      await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
      expect(await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth), path).toBeLessThanOrEqual(0);
    }
  });
}

test("a page that breaks keeps the navigation and offers a retry", async ({ page }) => {
  await register(page, uniqueEmail("broken"));
  await page.route("**/api/v1/budgets", (route) => route.fulfill({ json: {} }));
  await page.goto("/dashboard/budgets");
  await expect(page.getByText("This page hit a problem")).toBeVisible();
  await expect(page.getByRole("button", { name: "Try again" })).toBeVisible();
  await expect(page.getByRole("navigation", { name: "Main" }).getByRole("link", { name: "Goals" })).toBeVisible();
  await page.setViewportSize({ width: 390, height: 844 });
  await expect(page.getByRole("button", { name: "Open navigation" })).toBeVisible();
});

test("a busy server does not sign people out", async ({ page }) => {
  await register(page, uniqueEmail("busy"));
  await page.route("**/api/v1/budgets", (route) => route.fulfill({ status: 401, json: {} }));
  await page.route("**/api/v1/auth/refresh", (route) => route.fulfill({ status: 503, json: {} }));
  await page.goto("/dashboard/budgets");
  await expect(page.getByText("Budgets did not load")).toBeVisible();
  await expect(page).toHaveURL(/\/dashboard\/budgets/);
});

test("a sign-up or sign-in sent before scripts load keeps the password out of the address", async ({ browser }) => {
  const context = await browser.newContext({ javaScriptEnabled: false });
  const page = await context.newPage();
  for (const path of ["/auth/register", "/auth/login"]) {
    await page.goto(path);
    await page.locator("#password").fill(PASSWORD);
    const sent = page.waitForRequest((request) => request.isNavigationRequest());
    await page.locator("button[type=submit]").click();
    expect((await sent).url(), path).not.toContain("password");
  }
  await context.close();
});
