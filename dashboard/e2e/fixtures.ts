import { createHash, randomBytes } from "node:crypto";
import {
  test as base,
  expect,
  type APIRequestContext,
  type Locator,
  type Page,
  type PlaywrightWorkerArgs,
  type Request,
} from "@playwright/test";
import type { AccessToken, ClientKind, Day, DaySummary, TargetHistory } from "../src/lib/api";
import { ADDRESS_HEADER, BASE_URL, ownerPassword, sql } from "./stack";

export { expect };

interface Item {
  name: string;
  kcal: number;
  protein: number;
  carbs: number;
  fat: number;
  time: string;
  /** In g or ml. Without it, the entry is an estimate. */
  amount?: number;
  basis?: "G" | "ML";
}

interface Targets {
  kcal?: number;
  protein?: number;
  carbs?: number;
  fat?: number;
  effectiveFrom?: string;
}

/** The API with a session of its own, to prepare data and to compare with. */
export class Api {
  private constructor(private readonly context: APIRequestContext) {}

  static async logIn(context: APIRequestContext): Promise<Api> {
    const response = await context.post("/api/v1/auth/login", { data: { password: ownerPassword() } });
    expect(response.status()).toBe(200);
    return new Api(context);
  }

  async today(): Promise<Day> {
    const { date } = await this.get("/summary/today");
    return this.day(date);
  }

  day(date: string): Promise<Day> {
    return this.get(`/days/${date}`);
  }

  /** Both days are included. The oldest first. */
  async days(from: string, to: string): Promise<DaySummary[]> {
    return (await this.get(`/days?from=${from}&to=${to}`)).days;
  }

  targets(): Promise<TargetHistory> {
    return this.get("/targets/history");
  }

  /** Tokens and logins, newest first. */
  async tokens(): Promise<AccessToken[]> {
    return (await this.get("/tokens")).tokens;
  }

  async createToken(kind: ClientKind, label: string): Promise<void> {
    expect((await this.context.post("/api/v1/tokens", { data: { kind, label } })).status()).toBe(201);
  }

  async revokeToken(id: string): Promise<void> {
    expect((await this.context.delete(`/api/v1/tokens/${id}`)).status()).toBe(204);
  }

  async refuseConnection(id: string): Promise<void> {
    expect((await this.context.post(`/api/v1/connections/${id}`, { data: { allow: false } })).status()).toBe(200);
  }

  async deleteEntry(id: string): Promise<void> {
    expect((await this.context.delete(`/api/v1/entries/${id}`)).status()).toBe(200);
  }

  async deleteTargets(effectiveFrom: string): Promise<void> {
    expect((await this.context.delete(`/api/v1/targets/${effectiveFrom}`)).status()).toBe(204);
  }

  async setTargets(targets: Targets): Promise<void> {
    expect((await this.context.put("/api/v1/targets", { data: targets })).status()).toBe(200);
  }

  async log(...items: Item[]): Promise<void> {
    const { date } = await this.get("/summary/today");
    await this.logOn(date, ...items);
  }

  async logOn(date: string, ...items: Item[]): Promise<void> {
    for (const { name, time, amount, basis = "G", ...values } of items) {
      let item: object = { estimate: { description: name, ...values } };
      if (amount !== undefined) {
        const product = await this.context.post("/api/v1/products", { data: { name, basis, ...values } });
        expect(product.status()).toBe(201);
        item = { productId: (await product.json()).product.id, amount };
      }
      const meal = await this.context.post("/api/v1/meals", {
        data: { idempotencyKey: randomBytes(8).toString("hex"), eatenAt: `${date}T${time}`, items: [item] },
      });
      expect(meal.status()).toBe(201);
    }
  }

  private async get(path: string) {
    const response = await this.context.get(`/api/v1${path}`);
    expect(response.status()).toBe(200);
    return response.json();
  }
}

/** Invented. Values of products are per 100 g or ml. */
export const FULL_DAY: Item[] = [
  { name: "Example Skyr", kcal: 63, protein: 11, carbs: 4, fat: 0.2, time: "07:15", amount: 250 },
  { name: "Example Oat Drink", kcal: 46, protein: 1, carbs: 6.7, fat: 1.5, time: "07:15", amount: 187.5, basis: "ML" },
  { name: "Banana", kcal: 105, protein: 1.3, carbs: 27, fat: 0.4, time: "10:30" },
  { name: "Example Lentil Soup", kcal: 88, protein: 5.4, carbs: 11.2, fat: 2.1, time: "12:45", amount: 400 },
  { name: "Slice of birthday cake at the office", kcal: 410, protein: 5.5, carbs: 52, fat: 20.3, time: "15:00" },
];

export const TARGETS = { kcal: 2200, protein: 150, carbs: 240, fat: 70 };

/** Removes everything that is stored on the server, and logs in. */
export async function startWithoutData(
  playwright: PlaywrightWorkerArgs["playwright"],
): Promise<{ api: Api; dispose: () => Promise<void> }> {
  sql("TRUNCATE meal_entry, meal_log, product, targets, access_token, oauth_app, oauth_request, oauth_code");
  const context = await playwright.request.newContext({
    baseURL: BASE_URL,
    ignoreHTTPSErrors: true,
    extraHTTPHeaders: { "X-Requested-With": "sammich" },
  });
  return { api: await Api.logIn(context), dispose: () => context.dispose() };
}

export const test = base.extend<{ api: Api; address: string; apiRequests: Request[] }>({
  /** An IPv6 network of the range for documentation. */
  address: async ({}, provide) => {
    const [first, second] = [randomBytes(2), randomBytes(2)].map((part) => part.toString("hex"));
    await provide(`2001:db8:${first}:${second}::1`);
  },
  extraHTTPHeaders: async ({ address }, provide) => {
    await provide({ [ADDRESS_HEADER]: address });
  },
  api: async ({ playwright }, provide) => {
    const { api, dispose } = await startWithoutData(playwright);
    await provide(api);
    await dispose();
  },
  /** All requests of the page to the API so far. */
  apiRequests: async ({ page }, provide) => {
    const requests: Request[] = [];
    page.on("request", (request) => {
      if (new URL(request.url()).pathname.startsWith("/api/")) {
        requests.push(request);
      }
    });
    await provide(requests);
  },
});

export async function submitPassword(page: Page, password: string): Promise<void> {
  await page.getByLabel("Owner password").fill(password);
  await page.getByRole("button", { name: "Log in" }).click();
}

/** Opens the dashboard, logs in and waits for the day. */
export async function openToday(page: Page): Promise<void> {
  await page.goto("/");
  await submitPassword(page, ownerPassword());
  await expect(page.getByText("As of")).toBeVisible();
}

/** The card for the calories and the macronutrients. */
export const dailyStack = (page: Page) => page.getByRole("region", { name: "Daily stack" });

/** Opens the targets, logs in and waits for them. */
export async function openTargets(page: Page): Promise<void> {
  await page.goto("/targets");
  await submitPassword(page, ownerPassword());
  await expect(page.getByRole("heading", { name: "Current targets" })).toBeVisible();
}

/** Opens the tokens, logs in and waits for them. */
export async function openTokens(page: Page): Promise<void> {
  await page.goto("/tokens");
  await submitPassword(page, ownerPassword());
  await expect(page.getByRole("heading", { name: "Tokens and logins" })).toBeVisible();
}

/** Opens a week or a day of the history, logs in and waits for it. */
export async function openHistory(page: Page, query = ""): Promise<void> {
  await page.goto(`/history${query}`);
  await submitPassword(page, ownerPassword());
  await expect(page.getByText("As of")).toBeVisible();
}

/** Targets that started in the past. The API only sets those that start today or later. */
export function setPastTargets(effectiveFrom: string, targets: Omit<Targets, "effectiveFrom">): void {
  const { kcal = null, protein = null, carbs = null, fat = null } = targets;
  sql(`INSERT INTO targets (effective_from, kcal, protein, carbs, fat)
    VALUES ('${effectiveFrom}', ${kcal}, ${protein}, ${carbs}, ${fat})`);
}

/**
 * A week before the current one, by its Monday, with every kind of day: from Monday to Sunday over all targets, with
 * estimates, without entries, with other targets, with only one target, without targets, and with the largest values.
 */
export async function logWeek(api: Api): Promise<string> {
  const monday = addDays(mondayOf((await api.today()).date), -7);
  const [cake, banana] = [FULL_DAY[4]!, FULL_DAY[2]!];
  setPastTargets(monday, { kcal: 1000, protein: 40, carbs: 240, fat: 35 });
  setPastTargets(addDays(monday, 3), TARGETS);
  setPastTargets(addDays(monday, 4), { protein: 150.5 });
  setPastTargets(addDays(monday, 5), {});
  setPastTargets(addDays(monday, 6), { kcal: 100_000, protein: 12_345.5 });
  await api.logOn(monday, ...FULL_DAY);
  await api.logOn(addDays(monday, 1), cake, banana);
  await api.logOn(addDays(monday, 3), banana);
  await api.logOn(addDays(monday, 4), banana, { ...cake, time: "23:59" });
  await api.logOn(addDays(monday, 5), { ...banana, time: "00:00" });
  await api.logOn(addDays(monday, 6), ...difficultDay(2));
  return monday;
}

/** Opens the dialog of the entry with this name. */
export async function openEntry(page: Page, name: string): Promise<Locator> {
  await page.getByRole("button", { name: `Edit ${name}` }).click();
  const dialog = page.getByRole("dialog", { name });
  await expect(dialog).toBeVisible();
  return dialog;
}

/** For example "2026-12-29" and 3 become "2027-01-01". */
export function addDays(date: string, days: number): string {
  const time = new Date(`${date}T00:00:00Z`);
  time.setUTCDate(time.getUTCDate() + days);
  return time.toISOString().slice(0, 10);
}

/** The Monday of the week with this day. */
export const mondayOf = (date: string): string => addDays(date, -((new Date(`${date}T00:00:00Z`).getUTCDay() + 6) % 7));

/** As the dashboard writes it for en-US: 12/29/2026. */
export function usDate(date: string): string {
  const [year, month, day] = date.split("-");
  return `${month}/${day}/${year}`;
}

/** Every refresh fails, but changes still reach the server. */
export async function withoutRefresh(page: Page, action: () => Promise<void>): Promise<void> {
  const refreshes = /\/api\/v1\/(summary\/today|targets\/history|tokens)$/;
  // Creating a token has the same address as the list.
  await page.route(refreshes, (route) => (route.request().method() === "GET" ? route.abort() : route.fallback()));
  await action();
  await page.unroute(refreshes);
}

/** What the browser does when the user leaves the tab and comes back. Playwright cannot hide a tab itself. */
export async function returnToTab(page: Page): Promise<void> {
  await page.evaluate(() => {
    for (const state of ["hidden", "visible"]) {
      Object.defineProperty(document, "visibilityState", { value: state, configurable: true });
      document.dispatchEvent(new Event("visibilitychange"));
    }
  });
}

/**
 * The connection comes back, but the request that the page then sends by itself still gets lost. So the button to try
 * again stays.
 */
export async function reconnectInVain(page: Page): Promise<void> {
  await page.route("**/api/**", (route) => route.abort());
  const lost = page.waitForEvent("requestfailed", (request) => request.url().includes("/api/"));
  await page.context().setOffline(false);
  await lost;
  await page.unroute("**/api/**");
}

/** Ends all sessions on the server. The browser keeps its cookie. */
export function endSessions(): void {
  sql("UPDATE access_token SET revoked_at = now()");
}

/** While the action runs, every query for a day or for this table fails, so the server answers with a real error 500. */
export async function withServerError(
  action: () => Promise<void>,
  table: "meal_entry" | "targets" | "access_token" | "oauth_request" = "meal_entry",
): Promise<void> {
  sql(`ALTER TABLE ${table} RENAME TO ${table}_away`);
  try {
    await action();
  } finally {
    sql(`ALTER TABLE ${table}_away RENAME TO ${table}`);
  }
}

/** Fails until the address of the page is blocked, without using the form. */
export async function blockAddress(page: Page): Promise<void> {
  for (let attempt = 0; attempt < 10; attempt++) {
    const response = await page.request.post("/api/v1/auth/login", { data: { password: "wrong example" } });
    expect(response.status()).toBe(401);
  }
}

/** The next change of an entry, of targets or of a token reaches the server and is stored, but its answer gets lost. */
export async function loseAnswer(page: Page): Promise<void> {
  let isLost = false;
  await page.route(/\/api\/v1\/(entries\/|targets(\/\d|$)|tokens)/, async (route) => {
    if (isLost || route.request().method() === "GET") {
      return route.fallback();
    }
    isLost = true;
    expect((await route.fetch()).ok()).toBe(true);
    await route.abort();
  });
}

/** Lets the page copy, as every browser does after a click. Only Chromium asks for a permission in tests. */
export async function acceptCopying(page: Page): Promise<void> {
  if (page.context().browser()?.browserType().name() === "chromium") {
    await page.context().grantPermissions(["clipboard-read", "clipboard-write"]);
  }
}

/** The browser refuses to copy, as it does without a permission. */
export async function refuseCopying(page: Page): Promise<void> {
  await page.addInitScript(() => {
    navigator.clipboard.writeText = () => Promise.reject(new DOMException("Refused", "NotAllowedError"));
  });
}

/** Like Safari, WebKit on macOS reaches buttons only with this combination. */
export const tabKey = (browserName: string) =>
  browserName === "webkit" && process.platform === "darwin" ? "Alt+Tab" : "Tab";

/** Invented: long without a place to break, long with spaces, from right to left, and with other characters. */
const DIFFICULT_NAMES = [
  "W".repeat(200),
  "Homemade casserole with many vegetables ".repeat(5).trim(),
  "حساء العدس مع الخبز الطازج ".repeat(8).slice(0, 199) + "ة",
  "Żurek z białą kiełbasą",
];

/** Entries with difficult names. The first two have the largest values the API accepts, so the day has five digits. */
export function difficultDay(count: number): Item[] {
  return Array.from({ length: count }, (_, index) => {
    const name = `${DIFFICULT_NAMES[index % DIFFICULT_NAMES.length]}`;
    const time = `${String(index % 24).padStart(2, "0")}:45`;
    return index < 2
      ? { name, time, kcal: 9999.99, protein: 999.99, carbs: 999.99, fat: 999.99 }
      : { name, time, kcal: 105.25, protein: 1.25, carbs: 27.75, fat: 0.35 };
  });
}

/** The address of the invented app. Nothing is there: `answerAsApp` answers instead. */
export const APP_ADDRESS = "https://app.example.org/callback";

/** What an app keeps while the owner decides. */
export interface AppRequest {
  /** Where the app sends the browser. */
  authorizeUrl: string;
  clientId: string;
  redirectUri: string;
  state: string;
  verifier: string;
}

/** Registers an app, as every app does it that knows only the address of Sammich. */
export async function registerApp(
  page: Page,
  { name = "Example App", redirectUri = APP_ADDRESS }: { name?: string | null; redirectUri?: string } = {},
): Promise<AppRequest> {
  // Has the address of the test, unlike the fixture "api", because one address can register only 10 apps.
  const response = await page.request.post("/oauth/register", {
    data: { ...(name === null ? {} : { client_name: name }), redirect_uris: [redirectUri], token_endpoint_auth_method: "none" },
  });
  expect(response.status()).toBe(201);
  const clientId: string = (await response.json()).client_id;
  const verifier = randomBytes(32).toString("base64url");
  // Has characters that must be encoded.
  const state = `${randomBytes(8).toString("hex")} &=+/ü`;
  const parameters = new URLSearchParams({
    response_type: "code",
    client_id: clientId,
    redirect_uri: redirectUri,
    state,
    code_challenge: createHash("sha256").update(verifier).digest("base64url"),
    code_challenge_method: "S256",
    scope: "diary",
    resource: `${BASE_URL}/mcp`,
  });
  return { authorizeUrl: `${BASE_URL}/oauth/authorize?${parameters}`, clientId, redirectUri, state, verifier };
}

/**
 * Answers at the address of the app. With the status 204, the browser stays on the page, as it does when an address
 * opens an app on the device. Returns the addresses the browser was sent to. They have codes, so never print them.
 */
export async function answerAsApp(page: Page, status: 200 | 204 = 200): Promise<URL[]> {
  const arrived: URL[] = [];
  const { origin } = new URL(APP_ADDRESS);
  await page.route(`${origin}/**`, async (route) => {
    const url = new URL(route.request().url());
    if (url.pathname === new URL(APP_ADDRESS).pathname) {
      arrived.push(url);
    }
    await (status === 204
      ? route.fulfill({ status })
      : route.fulfill({ contentType: "text/html", body: "<title>Example App</title><h1>Example App</h1>" }));
  });
  return arrived;
}

/** Opens the page for agreeing as an app does it, logs in and waits for the question. */
export async function openConnect(page: Page, options: Parameters<typeof registerApp>[1] = {}): Promise<AppRequest> {
  const app = await registerApp(page, options);
  await page.goto(app.authorizeUrl);
  await submitPassword(page, ownerPassword());
  await expect(decisionButton(page, "Allow")).toBeVisible();
  return app;
}

export const decisionButton = (page: Page, name: "Allow" | "Refuse") => page.getByRole("button", { name, exact: true });

/** Both buttons do nothing in their first second. */
export async function waitUntilReady(page: Page): Promise<void> {
  await expect(decisionButton(page, "Allow")).toHaveAttribute("aria-disabled", "false");
}

export async function decide(page: Page, name: "Allow" | "Refuse"): Promise<void> {
  await waitUntilReady(page);
  await decisionButton(page, name).click();
}

/** The next decision reaches the server and is stored, but its answer gets lost. */
export async function loseDecision(page: Page): Promise<void> {
  await page.route("**/api/v1/connections/*", async (route) => {
    if (route.request().method() === "GET") {
      return route.fallback();
    }
    expect((await route.fetch()).ok()).toBe(true);
    await route.abort();
  });
}
