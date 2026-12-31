import { execFileSync } from "node:child_process";
import { cpSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import path from "node:path";
import type { Page, Response } from "@playwright/test";
import {
  addDays,
  dailyStack,
  decide,
  endSessions,
  expect,
  FULL_DAY,
  openToday,
  registerApp,
  submitPassword,
  TARGETS,
  test as base,
} from "./fixtures";
import { Proxy } from "./proxy";
import { APP_PORT, NEXT_PORT, OFFLINE_PORT, ownerPassword, startNextVersion, stopNextVersion } from "./stack";

/*
 * The service worker and the stored day. The browser reaches the stack through a proxy of this file, which can disappear,
 * answer with 502 or switch to another version. Chromium has no service worker behind a certificate it does not trust,
 * but treats http://localhost as secure. WebKit keeps the session only with HTTPS, and trusts the certificate here.
 */
const test = base.extend<{ front: Proxy }>({
  front: async ({ browserName }, provide) => {
    const front = new Proxy({ port: OFFLINE_PORT, secure: browserName === "webkit" });
    await front.start();
    await provide(front);
    await front.stop();
  },
  baseURL: async ({ front }, provide) => provide(front.url),
});
test.use({ serviceWorkers: "allow" });

const KEY = "sammich.today";
const banana = FULL_DAY[2]!;
const PAGES = ["/", "/history", "/targets", "/tokens"];
const oldData = (page: Page) => page.getByText("Old data", { exact: true });
const unreachable = (page: Page) => page.getByRole("alert").filter({ hasText: "Sammich cannot be reached." });
const storedDay = (page: Page) => page.evaluate((key) => localStorage.getItem(key), KEY);

/** Waits until the service worker has stored everything and answers the next page. */
async function waitForFiles(page: Page): Promise<void> {
  await page.evaluate(async () => {
    const { active } = await navigator.serviceWorker.ready;
    if (active!.state !== "activated") {
      await new Promise((resolve) => active!.addEventListener("statechange", resolve, { once: true }));
    }
  });
}

/** One visit with a login. */
async function visit(page: Page): Promise<void> {
  await openToday(page);
  await waitForFiles(page);
}

/** The names of all caches with the paths and parameters they have. */
const cached = (page: Page) =>
  page.evaluate(async () => {
    const result: Record<string, string[]> = {};
    for (const name of await caches.keys()) {
      const requests = await (await caches.open(name)).keys();
      result[name] = requests.map(({ url }) => url.slice(location.origin.length)).sort();
    }
    return result;
  });

/** What the service worker of this server stores: the name of its cache and all paths. */
async function filesOf(port: number): Promise<{ name: string; files: string[] }> {
  const text = await (await fetch(`http://127.0.0.1:${port}/sw.js`)).text();
  const version = /^const VERSION = "(\w+)";$/m.exec(text)![1];
  const list: [string, string][] = JSON.parse(/^const FILES = (\[[\s\S]*?\n\]);$/m.exec(text)![1]!);
  return { name: `sammich-${version}`, files: list.map(([file]) => file).sort() };
}

const policy = (response: Response | null) => response!.headers()["content-security-policy"];

const WAYS: { name: string; lose: (page: Page, front: Proxy) => Promise<unknown> }[] = [
  { name: "without a connection", lose: (page) => page.context().setOffline(true) },
  { name: "with a stopped server", lose: (_, front) => front.stop() },
  {
    name: "with a proxy that answers 502",
    lose: async (_, front) => {
      front.mode = "bad gateway";
    },
  },
];
for (const { name, lose } of WAYS) {
  test(`every page opens ${name}, and only the today screen has old data`, async ({ page, api, front }) => {
    const problems: string[] = [];
    page.on("pageerror", (error) => problems.push(error.message));
    await page.exposeFunction("reportViolation", (text: string) => problems.push(text));
    await page.addInitScript(() =>
      document.addEventListener("securitypolicyviolation", ({ violatedDirective, blockedURI }) =>
        (window as unknown as { reportViolation: (text: string) => void }).reportViolation(
          `${violatedDirective} ${blockedURI}`,
        ),
      ),
    );
    page.on("request", (request) => expect(new URL(request.url()).origin).toBe(front.url));
    await api.setTargets(TARGETS);
    await api.log(banana);
    await visit(page);
    const time = await page.locator("footer time").textContent();
    const { date } = await api.today();
    const policies = new Map<string, string | undefined>();
    for (const address of PAGES) {
      policies.set(address, (await page.request.get(address)).headers()["content-security-policy"]);
    }
    await lose(page, front);
    try {
      for (const address of ["/", "/?example=1"]) {
        const response = await page.goto(address);
        expect(response!.fromServiceWorker()).toBe(true);
        expect(policy(response)).toBe(policies.get("/"));
        await expect(page.getByText("Banana")).toBeVisible();
        await expect(dailyStack(page)).toContainText("105 of 2,200 kcal eaten");
        await expect(oldData(page)).toBeVisible();
        await expect(unreachable(page)).toContainText(`You see old data from ${time}.`);
        await expect(page.locator("footer time")).toHaveText(time!);
      }
      for (const address of ["/history", `/history?week=${date}`, `/history?date=${date}`, "/targets", "/tokens"]) {
        const response = await page.goto(address);
        expect(response!.fromServiceWorker()).toBe(true);
        expect(policy(response)).toBe(policies.get(address.replace(/\?.*/, "")));
        expect(policy(response)).toContain("script-src 'self' 'sha256-");
        await expect(unreachable(page)).toBeVisible();
        await expect(page.getByText("Banana")).toHaveCount(0);
        await expect(oldData(page)).toHaveCount(0);
        expect(new URL(page.url()).search).toBe(new URL(address, front.url).search);
      }
      // The links work, too.
      await page.getByRole("link", { name: "Today", exact: true }).click();
      await expect(oldData(page)).toBeVisible();
    } finally {
      if (name === "with a stopped server") {
        await front.start();
      }
    }
    expect(problems).toEqual([]);
  });
}

test("nothing in the console while the service worker answers", async ({ page, api }) => {
  void api;
  await visit(page);
  const messages: string[] = [];
  page.on("console", (message) => messages.push(message.text()));
  page.on("pageerror", (error) => messages.push(error.message));
  for (const address of PAGES) {
    await page.goto(address);
    await expect(page.getByRole("main")).toHaveAttribute("aria-busy", "false");
  }
  expect(messages).toEqual([]);
});

test("a server that never answers is waited for, but not forever", async ({ page, api, front }) => {
  test.setTimeout(60_000);
  await api.log(banana);
  await visit(page);
  front.mode = "silent";
  const start = Date.now();
  const response = await page.goto("/");
  expect(response!.fromServiceWorker()).toBe(true);
  expect(Date.now() - start).toBeGreaterThan(4500);
  await expect(page.getByText("Loading …")).toBeVisible();
  await expect(oldData(page)).toBeVisible({ timeout: 20_000 });
  await expect(page.getByText("Banana")).toBeVisible();
});

test("the page loads by itself when the connection comes back", async ({ page, api, context }) => {
  await api.log(banana);
  await visit(page);
  await context.setOffline(true);
  await page.goto("/");
  await expect(oldData(page)).toBeVisible();
  await api.log(FULL_DAY[3]!);

  await context.setOffline(false);
  await expect(page.getByText("Example Lentil Soup")).toBeVisible();
  await expect(oldData(page)).toHaveCount(0);
  await expect(unreachable(page)).toHaveCount(0);

  await context.setOffline(true);
  await page.goto("/targets");
  await expect(unreachable(page)).toBeVisible();
  await context.setOffline(false);
  await expect(page.getByRole("heading", { name: "Current targets" })).toBeVisible();
  await expect(unreachable(page)).toHaveCount(0);
});

for (const timezoneId of ["Europe/Berlin", "Pacific/Auckland", "America/Los_Angeles"]) {
  test.describe(`on a device in ${timezoneId}`, () => {
    test.use({ timezoneId });

    test("a stored day is shown until midnight of the server and removed after it", async ({ page, api, context }) => {
      await api.log(banana);
      await visit(page);
      const { date } = await api.today();
      // Berlin is one or two hours ahead of UTC.
      const hour = new Intl.DateTimeFormat("en", { timeZone: "Europe/Berlin", hour: "2-digit", hourCycle: "h23" });
      const utc = Date.parse(`${addDays(date, 1)}T00:00:00Z`);
      const midnight = [1, 2].map((hours) => utc - hours * 3_600_000).find((time) => hour.format(time) === "00")!;
      await context.setOffline(true);

      await page.clock.setSystemTime(midnight - 30_000);
      await page.goto("/");
      await expect(page.getByText("Banana")).toBeVisible();
      await expect(oldData(page)).toBeVisible();

      await page.clock.setSystemTime(midnight + 5_000);
      await page.goto("/");
      await expect(unreachable(page)).toBeVisible();
      await expect(page.getByText("Banana")).toHaveCount(0);
      await expect(oldData(page)).toHaveCount(0);
      expect(await storedDay(page)).toBeNull();
    });
  });
}

test("a stored day that is over is removed on every page", async ({ page, api, context }) => {
  void api;
  await visit(page);
  const day = await storedDay(page);
  await context.setOffline(true);
  await page.clock.setSystemTime(Date.now() + 25 * 3_600_000);
  for (const address of PAGES) {
    await page.evaluate(([key, value]) => localStorage.setItem(key!, value!), [KEY, day!]);
    await page.goto(address);
    await expect(unreachable(page)).toBeVisible();
    expect(await storedDay(page)).toBeNull();
  }
});

test("only the static files and one day are stored", async ({ page, api, front }) => {
  await api.log(banana);
  await visit(page);
  const day = await api.today();
  await page.goto("/history");
  await expect(page.getByText("As of")).toBeVisible();
  await page.goto("/targets");
  await expect(page.getByRole("heading", { name: "Current targets" })).toBeVisible();
  await page.goto("/tokens");
  await page.getByLabel("Label").fill("Example");
  await page.getByRole("button", { name: "Create token" }).click();
  const token = (await page.locator("code").textContent())!;
  await page.getByRole("button", { name: "Close" }).click();
  await page.goto("/unknown");
  await page.goto((await registerApp(page)).authorizeUrl.replace(/^https:\/\/localhost:\d+/, front.url));
  // The server sends the browser to its public address.
  const { pathname, search } = new URL(page.url());
  await page.goto(pathname + search);
  await expect(page.getByRole("button", { name: "Allow" })).toBeVisible();

  const { name, files } = await filesOf(APP_PORT);
  expect(await cached(page)).toEqual({ [name]: files });
  const expected = ["/", "/apple-icon.png", "/history", "/icon.svg", "/icons/icon-192.png", "/icons/icon-512.png"];
  expected.push("/icons/maskable-512.png", "/manifest.json", "/targets", "/tokens");
  expect(files.filter((file) => !file.startsWith("/_next/static/"))).toEqual(expected);

  const stored = await page.evaluate(async () => {
    const contents: string[] = [];
    let size = 0;
    for (const cacheName of await caches.keys()) {
      const cache = await caches.open(cacheName);
      for (const request of await cache.keys()) {
        const response = (await cache.match(request))!;
        contents.push(`${request.url} ${JSON.stringify([...response.headers])}`);
        const body = await response.blob();
        size += body.size;
        contents.push(await body.text());
      }
    }
    return {
      local: { ...localStorage },
      session: { ...sessionStorage },
      databases: await indexedDB.databases(),
      cookies: document.cookie,
      contents: contents.join("\n"),
      size,
    };
  });
  const { local, contents, size, ...others } = stored;
  expect(others).toEqual({ session: {}, databases: [], cookies: "" });
  expect(Object.keys(local)).toEqual([KEY]);
  const { arrivedAt, day: kept, ...rest } = JSON.parse(local[KEY]!);
  expect(rest).toEqual({});
  expect({ ...kept, updatedAt: "" }).toEqual({ ...day, updatedAt: "" });
  expect(Math.abs(Date.now() - arrivedAt)).toBeLessThan(60_000);
  // Compared to false, so that neither can be in the output.
  for (const secret of [ownerPassword(), token, search.slice("?request=".length)]) {
    expect(secret.length).toBeGreaterThan(20);
    expect((contents + JSON.stringify(local)).includes(secret)).toBe(false);
  }
  test.info().annotations.push({ type: "stored files", description: `${files.length} files, ${size} bytes` });
  expect(size).toBeLessThan(2_000_000);
});

/** Notes what is in the storage at the moment the login appears. */
async function watchLogin(page: Page): Promise<void> {
  await page.addInitScript((key) => {
    new MutationObserver(() => {
      const state = window as unknown as { atLogin?: string };
      if (state.atLogin === undefined && document.getElementById("password")) {
        state.atLogin = String(localStorage.getItem(key));
      }
    }).observe(document, { childList: true, subtree: true });
  }, KEY);
}
const atLogin = (page: Page) => page.evaluate(() => (window as unknown as { atLogin?: string }).atLogin);

test("a logout removes the stored day before the login appears", async ({ page, api, context }) => {
  await api.log(banana);
  await visit(page);
  await watchLogin(page);
  await page.reload();
  await expect(page.getByText("Banana")).toBeVisible();
  expect(await storedDay(page)).toContain("Banana");
  // One that fails removes nothing, because the owner is still logged in.
  await context.setOffline(true);
  await page.getByRole("button", { name: "Log out" }).click();
  await expect(page.getByText("You are still logged in.")).toBeVisible();
  expect(await storedDay(page)).toContain("Banana");
  await context.setOffline(false);
  await page.getByRole("button", { name: "Log out" }).click();
  await expect(page.getByText("You are logged out.")).toBeVisible();
  expect(await atLogin(page)).toBe("null");

  await context.setOffline(true);
  await page.goto("/");
  await expect(unreachable(page)).toBeVisible();
  await expect(page.getByText("Banana")).toHaveCount(0);
});

for (const address of [...PAGES, "/history?date=2026-03-11", "/connect?request=00000000-0000-4000-8000-000000000000"]) {
  test(`a revoked session removes the stored day before the login appears: ${address}`, async ({ page, api }) => {
    await api.log(banana);
    await visit(page);
    expect(await storedDay(page)).toContain("Banana");
    endSessions();
    await watchLogin(page);
    await page.goto(address);
    await expect(page.getByLabel("Owner password")).toBeVisible();
    expect(await atLogin(page)).toBe("null");
    expect(await storedDay(page)).toBeNull();
  });
}

test("the page for agreeing has nothing to do with the service worker", async ({ page, api, front }) => {
  void api;
  await page.goto((await registerApp(page)).authorizeUrl.replace(/^https:\/\/localhost:\d+/, front.url));
  const { pathname, search } = new URL(page.url());
  const address = pathname + search;
  await page.goto(address);
  await submitPassword(page, ownerPassword());
  await expect(page.getByRole("button", { name: "Allow" })).toBeVisible();
  await page.waitForTimeout(500);
  expect(await page.evaluate(async () => (await navigator.serviceWorker.getRegistrations()).length)).toBe(0);
  expect(await cached(page)).toEqual({});

  await page.goto("/");
  await waitForFiles(page);
  const response = await page.goto(address);
  expect(response!.fromServiceWorker()).toBe(false);
  await page.route("https://app.example.org/**", (route) => route.fulfill({ contentType: "text/html", body: "<title>Example App</title>" }));
  await decide(page, "Refuse");
  await expect(page).toHaveTitle("Example App");

  front.mode = "bad gateway";
  for (const other of [address, "/connect", "/unknown"]) {
    expect((await page.goto(other))!.status()).toBe(502);
    await expect(page.getByRole("heading", { name: "Example 502" })).toBeVisible();
  }
});

test("a storage with something else in it changes nothing", async ({ page, api, context }) => {
  await api.log(banana);
  await visit(page);
  const errors: string[] = [];
  page.on("pageerror", (error) => errors.push(error.message));
  const good = JSON.parse((await storedDay(page))!);
  const values = ["", "{", "null", "[]", "7", '"text"', "{}", JSON.stringify({ ...good, day: { ...good.day, entries: [{}] } })];
  values.push(JSON.stringify({ ...good, day: { ...good.day, timezone: "Example/Nowhere" } }));
  await context.setOffline(true);
  for (const value of values) {
    await page.evaluate(([key, text]) => localStorage.setItem(key!, text!), [KEY, value]);
    await page.goto("/");
    await expect(unreachable(page)).toBeVisible();
    await expect(page.getByText("As of")).toHaveCount(0);
  }
  await context.setOffline(false);
  await expect(page.getByText("Banana")).toBeVisible();
  expect(await storedDay(page)).toContain("Banana");
  expect(errors).toEqual([]);
});

for (const [name, script] of [
  ["without a storage", () => Object.defineProperty(window, "localStorage", { get: () => { throw new DOMException("Refused", "SecurityError"); } })],
  ["with a full storage", () => { Storage.prototype.setItem = () => { throw new DOMException("Full", "QuotaExceededError"); }; }],
  ["without service workers", () => { delete (Navigator.prototype as { serviceWorker?: unknown }).serviceWorker; }],
  ["without caches", () => { Object.defineProperty(window, "caches", { value: undefined }); ServiceWorkerContainer.prototype.register = () => Promise.reject(new DOMException("Refused", "SecurityError")); }],
] as const) {
  test(`a browser ${name} works as before`, async ({ page, api, context }) => {
    const errors: string[] = [];
    page.on("pageerror", (error) => errors.push(error.message));
    await page.addInitScript(script);
    await api.log(banana);
    await openToday(page);
    await expect(page.getByText("Banana")).toBeVisible();
    await context.setOffline(true);
    await page.getByRole("button", { name: "Refresh" }).click();
    await expect(oldData(page)).toBeVisible();
    await context.setOffline(false);
    await expect(oldData(page)).toHaveCount(0);
    await page.getByRole("button", { name: "Log out" }).click();
    await expect(page.getByText("You are logged out.")).toBeVisible();
    expect(errors).toEqual([]);
  });
}

/** The size of the screen changes nothing here, and starting another version takes time. */
test.describe("a new version", () => {
  test.skip(({ viewport }) => viewport?.width !== 375, "once per browser");
  test.describe.configure({ timeout: 90_000 });

  const DASHBOARD = path.resolve(import.meta.dirname, "..");
  const OLD_TEXT = "Today's meals";
  const NEW_TEXT = "Meals of today";
  let folder: string;

  // A second real build, with another text.
  test.beforeAll(async () => {
    test.setTimeout(240_000);
    mkdirSync(path.join(DASHBOARD, "test-results"), { recursive: true });
    folder = mkdtempSync(path.join(DASHBOARD, "test-results/next-"));
    for (const name of ["src", "public", "scripts", "next.config.ts", "tsconfig.json", "package.json"]) {
      cpSync(path.join(DASHBOARD, name), path.join(folder, name), { recursive: true });
    }
    const file = path.join(folder, "src/components/DayScreen.tsx");
    const code = readFileSync(file, "utf8");
    expect(code).toContain(OLD_TEXT);
    writeFileSync(file, code.replace(OLD_TEXT, NEW_TEXT));
    execFileSync("npm", ["run", "build"], { cwd: folder, stdio: "pipe" });
    await startNextVersion(path.join(folder, "out"));
  });
  test.afterAll(() => {
    stopNextVersion();
    rmSync(folder, { recursive: true, force: true });
  });

  const heading = (page: Page, name: string) => page.getByRole("heading", { name });

  test("is shown at the next visit, and its files replace the old ones", async ({ page, api, front, context }) => {
    void api;
    await visit(page);
    const [old, next] = [await filesOf(APP_PORT), await filesOf(NEXT_PORT)];
    expect(next.name).not.toBe(old.name);
    expect(await cached(page)).toEqual({ [old.name]: old.files });

    front.target = () => NEXT_PORT;
    await page.goto("/");
    await expect(heading(page, NEW_TEXT)).toBeVisible();
    await expect(heading(page, OLD_TEXT)).toHaveCount(0);
    await expect.poll(() => cached(page), { timeout: 20_000 }).toEqual({ [next.name]: next.files });
    await context.setOffline(true);
    await page.goto("/");
    await expect(oldData(page)).toBeVisible();
    await expect(heading(page, NEW_TEXT)).toBeVisible();
  });

  /** Waits until the browser has tried to store the new version and given up. */
  async function waitForFailure(page: Page): Promise<void> {
    await expect
      .poll(
        () =>
          page.evaluate(async () => {
            const { installing, waiting } = (await navigator.serviceWorker.getRegistration())!;
            return installing === null && waiting === null;
          }),
        { timeout: 20_000 },
      )
      .toBe(true);
  }

  for (const [name, target] of [
    // Only the service worker asks for this page now, and never the cache of the browser alone.
    ["the connection breaks", (file: string) => (file === "/tokens" ? null : NEXT_PORT)],
    ["the server still has a page of the old one", (file: string) => (file === "/tokens" ? APP_PORT : NEXT_PORT)],
  ] as const) {
    test(`changes nothing that is stored if ${name} while it is being stored`, async ({ page, api, front, context }) => {
      void api;
      await visit(page);
      const [old, next] = [await filesOf(APP_PORT), await filesOf(NEXT_PORT)];
      front.target = target;
      front.paths.length = 0;
      await page.goto("/");
      await expect(heading(page, NEW_TEXT)).toBeVisible();
      await expect.poll(() => front.paths).toContain("/tokens");
      await waitForFailure(page);
      expect(await cached(page)).toEqual({ [old.name]: old.files });

      // The complete old version, and nothing of the new one.
      await context.setOffline(true);
      for (const address of ["/tokens", "/"]) {
        expect((await page.goto(address))!.fromServiceWorker()).toBe(true);
        await expect(unreachable(page)).toBeVisible();
      }
      await expect(heading(page, OLD_TEXT)).toBeVisible();
      const loaded = await page.evaluate(() =>
        performance.getEntriesByType("resource").map(({ name: url }) => new URL(url).pathname),
      );
      const files = loaded.filter((file) => file.startsWith("/_next/"));
      expect(files.length).toBeGreaterThan(5);
      expect(files.filter((file) => !old.files.includes(file))).toEqual([]);

      await context.setOffline(false);
      front.target = () => NEXT_PORT;
      await page.goto("/");
      await expect(heading(page, NEW_TEXT)).toBeVisible();
      await expect.poll(() => cached(page), { timeout: 20_000 }).toEqual({ [next.name]: next.files });
    });
  }
});
