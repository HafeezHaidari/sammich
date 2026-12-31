import { chromium, type Locator, type Page } from "@playwright/test";
import {
  type Api,
  dailyStack,
  decisionButton,
  endSessions,
  expect,
  FULL_DAY,
  openConnect,
  openEntry,
  openHistory,
  openTargets,
  openToday,
  openTokens,
  TARGETS,
  test as base,
} from "./fixtures";

/*
 * Chromium keeps pages in memory for going back only in its new headless mode, and only without an option that Playwright
 * sets. So these tests start a browser of their own. WebKit cannot do this in a test.
 */
const test = base.extend<{ kept: Page }>({
  kept: async ({ baseURL, address, viewport, locale, timezoneId, extraHTTPHeaders }, provide) => {
    void address;
    const browser = await chromium.launch({
      channel: "chromium",
      ignoreDefaultArgs: ["--disable-back-forward-cache"],
    });
    const context = await browser.newContext({
      baseURL,
      viewport,
      locale,
      timezoneId,
      extraHTTPHeaders,
      ignoreHTTPSErrors: true,
      serviceWorkers: "block",
    });
    await provide(await context.newPage());
    await browser.close();
  },
});

test.skip(({ browserName }) => browserName !== "chromium", "only Chromium keeps pages in a test");

const banana = FULL_DAY[2]!;
const link = (page: Page, name: string) => page.getByRole("link", { name, exact: true });

/** Marks the page and leaves it with a click or in another way. */
async function leave(page: Page, action: () => Promise<unknown>): Promise<void> {
  await page.evaluate(() => {
    (window as unknown as { wasKept: boolean }).wasKept = true;
  });
  await action();
}

/** "page.goBack()" would wait for an event that never comes for a kept page. */
async function goBack(page: Page, path: string): Promise<void> {
  await page.evaluate(() => history.back()).catch(() => {});
  await expect(page).toHaveURL(new RegExp(`${path}$`));
  // The same page as before and not a new one. Otherwise the test would prove nothing.
  await expect
    .poll(() => page.evaluate(() => (window as unknown as { wasKept?: boolean }).wasKept === true).catch(() => false))
    .toBe(true);
}

test("the today screen shows a change that was made in the history", async ({ kept: page, api }) => {
  await api.log(FULL_DAY[0]!);
  await openToday(page);
  await expect(dailyStack(page)).toContainText("158 kcal eaten");
  const { date } = await api.today();
  await leave(page, () => page.goto(`/history?date=${date}`));
  const dialog = await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill("300");
  await dialog.getByRole("button", { name: "Save" }).click();
  await expect(page.getByText("The entry was changed.")).toBeVisible();

  await goBack(page, "/");
  await expect(dailyStack(page)).toContainText("189 kcal eaten");
  await expect(page.getByText("300 g")).toBeVisible();
});

test("the history shows a change that was made on the today screen", async ({ kept: page, api }) => {
  await api.log(banana);
  await openHistory(page);
  const today = page.getByRole("listitem").first();
  await expect(today).toContainText("105");
  await leave(page, () => link(page, "Today").click());
  const dialog = await openEntry(page, "Banana");
  await dialog.getByLabel("Energy").fill("106");
  await dialog.getByRole("button", { name: "Save" }).click();
  await expect(page.getByText("The entry was changed.")).toBeVisible();

  await goBack(page, "/history");
  await expect(today).toContainText("106");
});

test("the targets page shows targets that were set elsewhere", async ({ kept: page, api }) => {
  await api.setTargets(TARGETS);
  await openTargets(page);
  const current = page.getByRole("region", { name: "Current targets" });
  await expect(current).toContainText("2,200 kcal");
  await leave(page, () => link(page, "Today").click());
  await expect(page.getByText("As of")).toBeVisible();
  await api.setTargets({ ...TARGETS, kcal: 2100 });

  await goBack(page, "/targets");
  await expect(current).toContainText("2,100 kcal");
});

test("the tokens page shows a token that was created elsewhere", async ({ kept: page, api }) => {
  await openTokens(page);
  await expect(page.locator("main li")).toHaveCount(2);
  await leave(page, () => link(page, "Today").click());
  await expect(page.getByText("As of")).toBeVisible();
  await api.createToken("WIDGET", "Other");

  await goBack(page, "/tokens");
  await expect(page.locator("main li")).toHaveCount(3);
});

const VALUES: [string, string, (page: Page) => Promise<void>, (page: Page) => Locator][] = [
  ["history", "/history", openHistory, (page) => page.getByText("As of")],
  ["targets page", "/targets", openTargets, (page) => page.getByRole("heading", { name: "Current targets" })],
  ["tokens page", "/tokens", openTokens, (page) => page.getByRole("heading", { name: "Tokens and logins" })],
];
for (const [name, path, open, values] of VALUES) {
  test(`after a logout, the ${name} shows values only until the server has answered`, async ({ kept: page, api }) => {
    await api.setTargets(TARGETS);
    await open(page);
    await expect(values(page)).toBeVisible();
    await leave(page, () => link(page, "Today").click());
    await page.getByRole("button", { name: "Log out" }).click();
    await expect(page.getByText("You are logged out.")).toBeVisible();

    const answered = page.waitForResponse((response) => response.url().includes("/api/v1/"));
    await goBack(page, path);
    expect((await answered).status()).toBe(401);
    await expect(page.getByLabel("Owner password")).toBeVisible();
    await expect(values(page)).toHaveCount(0);
  });
}

test("the today screen shows the login after its session has ended elsewhere", async ({ kept: page, api }) => {
  await api.log(banana);
  await openToday(page);
  await leave(page, () => link(page, "Targets").click());
  await expect(page.getByRole("heading", { name: "Current targets" })).toBeVisible();
  endSessions();

  await goBack(page, "/");
  await expect(page.getByLabel("Owner password")).toBeVisible();
  await expect(page.getByText("Banana")).toHaveCount(0);
});

async function decideElsewhere(api: Api, page: Page): Promise<void> {
  const id = new URL(page.url()).searchParams.get("request")!;
  await api.refuseConnection(id);
}

test("a request that was decided elsewhere is not offered again", async ({ kept: page, api }) => {
  await openConnect(page);
  const { search } = new URL(page.url());
  await decideElsewhere(api, page);
  await leave(page, () => page.goto("/targets"));
  await expect(page.getByRole("heading", { name: "Current targets" })).toBeVisible();

  await goBack(page, `/connect\\${search}`);
  await expect(page.getByRole("heading", { name: "There is nothing to decide" })).toBeVisible();
  await expect(decisionButton(page, "Allow")).toHaveCount(0);
});

test("a token that was shown does not come back", async ({ kept: page, api }) => {
  void api;
  await openTokens(page);
  await page.getByLabel("Label").fill("Example");
  await page.getByRole("button", { name: "Create token" }).click();
  await expect(page.getByRole("dialog", { name: "Your new token" })).toBeVisible();
  // Never in the output of the test, also not when it fails.
  const token = (await page.locator("code").textContent())!;
  await leave(page, () => page.goto("/"));
  await expect(page.getByText("As of")).toBeVisible();

  await goBack(page, "/tokens");
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await expect(page.locator("main li")).toHaveCount(3);
  expect(await page.evaluate((text) => document.documentElement.outerHTML.includes(text), token)).toBe(false);
});
