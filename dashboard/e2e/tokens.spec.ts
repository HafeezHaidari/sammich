import type { APIResponse, Page, Request } from "@playwright/test";
import {
  acceptCopying,
  type Api,
  endSessions,
  expect,
  loseAnswer,
  openTargets,
  openTokens,
  refuseCopying,
  returnToTab,
  submitPassword,
  test as base,
  withoutRefresh,
  withServerError,
} from "./fixtures";
import { DIFFICULT_LABELS } from "./states";
import { ADDRESS_HEADER, BASE_URL, ownerPassword } from "./stack";

/*
 * Tokens must never be in the output of the tests. So they are compared to true or false, and no assertion waits for the
 * element that shows one, because Playwright would print it.
 */

type Send = (token: string, method: string, path: string, data?: unknown) => Promise<APIResponse>;

const test = base.extend<{ send: Send }>({
  /** Sends a request with a token, as a client without a browser. */
  send: async ({ playwright, address }, provide) => {
    const context = await playwright.request.newContext({
      baseURL: BASE_URL,
      ignoreHTTPSErrors: true,
      extraHTTPHeaders: { [ADDRESS_HEADER]: address, Accept: "application/json, text/event-stream" },
    });
    await provide((token, method, path, data) =>
      context.fetch(path, { method, data, headers: { Authorization: `Bearer ${token}` } }),
    );
    await context.dispose();
  },
});

const label = (page: Page) => page.getByLabel("Label");
const createButton = (page: Page) => page.getByRole("button", { name: "Create token" });
const created = (page: Page) => page.getByRole("dialog", { name: "Your new token" });
const warning = (page: Page) => page.getByText("may have been created that nobody has seen");
const revokeButton = (page: Page, name: string) => page.getByRole("button", { name: `Revoke ${name}` });
const writes = (requests: Request[]) => requests.filter((request) => ["POST", "DELETE"].includes(request.method()));
/** Without the login, which is a POST too. */
const creations = (requests: Request[]) => writes(requests).filter((request) => request.url().endsWith("/tokens"));

// The list shows when the session of the test was used for the first time, so that happens before the page loads it.
test.beforeEach(async ({ api }) => void (await api.tokens()));

async function create(page: Page, text: string, kind = "Widget"): Promise<string> {
  await page.getByRole("radio", { name: kind }).check();
  await label(page).fill(text);
  await createButton(page).click();
  return shownToken(page);
}

async function shownToken(page: Page): Promise<string> {
  await expect(created(page)).toBeVisible();
  const token = (await page.locator("code").textContent()) ?? "";
  expect(/^sammich_[\w-]{43}$/.test(token)).toBe(true);
  return token;
}

/** Whether the token is anywhere in the page, also where nobody can see it. */
async function isOnPage(page: Page, token: string): Promise<boolean> {
  const values = await page.locator("input").evaluateAll((inputs) => inputs.map((input) => (input as HTMLInputElement).value));
  return [await page.content(), ...values].some((text) => text.includes(token));
}

async function closeToken(page: Page): Promise<void> {
  await created(page).getByRole("button", { name: "Close" }).click();
  await expect(created(page)).toBeHidden();
}

const KINDS = { WIDGET: "Widget", SHORTCUT: "Shortcut", ASSISTANT: "AI app", SESSION: "Login to the dashboard" };

/** Compares the list with what the API says afterwards. */
async function expectListToMatch(page: Page, api: Api) {
  const tokens = await api.tokens();
  const time = (instant: string) =>
    new Intl.DateTimeFormat("en-US", {
      timeZone: "Europe/Berlin",
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
      hour: "numeric",
      minute: "2-digit",
    }).format(new Date(instant));
  await expect(page.locator("li")).toHaveText(
    tokens.map(({ label, kind, createdAt, lastUsedAt, expiresAt }) =>
      [
        label,
        KINDS[kind],
        `Created ${time(createdAt)}`,
        lastUsedAt === null ? "Never used" : `Last used ${time(lastUsedAt)}`,
        expiresAt === null ? "" : `Ends ${time(expiresAt)}`,
        "Revoke",
      ].join(""),
    ),
  );
  return tokens;
}

test("a token of each kind can do what the page says, and nothing else", async ({ page, api, send }) => {
  await openTokens(page);
  const estimate = { description: "Example", kcal: 100, protein: 1, carbs: 1, fat: 1 };
  const requests = {
    summary: ["GET", "/api/v1/summary/today"],
    products: ["GET", "/api/v1/products"],
    meal: ["POST", "/api/v1/meals", { idempotencyKey: "example-key", items: [{ estimate }] }],
    targets: ["PUT", "/api/v1/targets", { protein: 150 }],
    tokens: ["GET", "/api/v1/tokens"],
    newToken: ["POST", "/api/v1/tokens", { kind: "ASSISTANT", label: "Example" }],
    mcp: ["POST", "/mcp", { jsonrpc: "2.0", id: 1, method: "tools/list" }],
  } as const;
  const refused = { summary: 403, products: 403, meal: 403, targets: 403, tokens: 403, newToken: 403, mcp: 403 };
  const cases = [
    { kind: "Widget", expected: { ...refused, summary: 200 } },
    { kind: "Shortcut", expected: { ...refused, summary: 200, products: 200, meal: 201 } },
    { kind: "AI app", expected: { ...refused, mcp: 200 } },
  ];
  for (const { kind, expected } of cases) {
    const token = await create(page, `Example ${kind}`, kind);
    await closeToken(page);
    const answers: Record<string, number> = {};
    for (const [name, [method, path, data]] of Object.entries(requests)) {
      answers[name] = (await send(token, method, path, data)).status();
    }
    expect(answers, kind).toEqual(expected);
  }
  await page.reload();
  const tokens = await expectListToMatch(page, api);
  expect(tokens.map(({ kind, label }) => [kind, label])).toEqual([
    ["ASSISTANT", "Example AI app"],
    ["SHORTCUT", "Example Shortcut"],
    ["WIDGET", "Example Widget"],
    ["SESSION", "Dashboard"],
    ["SESSION", "Dashboard"],
  ]);
  expect(tokens.every(({ lastUsedAt }) => lastUsedAt !== null)).toBe(true);
});

test("the page is linked from the others and links to them", async ({ page }) => {
  await openTargets(page);
  await page.getByRole("link", { name: "Tokens" }).click();
  await expect(page).toHaveURL(/\/tokens$/);
  await expect(page).toHaveTitle("Tokens – Sammich");
  await expect(page.getByRole("link", { name: "Tokens" })).toHaveAttribute("aria-current", "page");
  await page.getByRole("link", { name: "Today" }).click();
  await expect(page.getByText("As of")).toBeVisible();
  await page.getByRole("link", { name: "Tokens" }).click();
  await expect(page.getByRole("heading", { name: "Tokens and logins" })).toBeVisible();
  await page.getByRole("link", { name: "Targets" }).click();
  await expect(page.getByRole("heading", { name: "Current targets" })).toBeVisible();
});

test("the token is shown once", async ({ page, api }) => {
  await openTokens(page);
  const first = await create(page, "Closed");
  await closeToken(page);
  expect(await isOnPage(page, first)).toBe(false);
  await expect(label(page)).toHaveValue("");
  await expectListToMatch(page, api);

  const second = await create(page, "Loaded again");
  await page.reload();
  await expect(page.locator("li")).toHaveCount(4);
  await expect(created(page)).toBeHidden();
  expect(await isOnPage(page, second)).toBe(false);

  // The dialog blocks the links, so the address is changed.
  const third = await create(page, "Gone back");
  await page.goto("/");
  await expect(page.getByText("As of")).toBeVisible();
  await page.goBack();
  await expect(page.locator("li")).toHaveCount(5);
  await expect(created(page)).toBeHidden();
  expect(await isOnPage(page, third)).toBe(false);
  await expect(label(page)).toHaveValue("");
});

test("a page that the browser keeps for going back has no token", async ({ page }) => {
  await openTokens(page);
  const token = await create(page, "Example");
  // Playwright turns this kind of cache off, so this is what the page would notice.
  const isRemoved = await page.evaluate((text) => {
    dispatchEvent(new PageTransitionEvent("pagehide", { persisted: true }));
    return !document.documentElement.outerHTML.includes(text);
  }, token);
  expect(isRemoved).toBe(true);
});

test("nothing in the background removes the token", async ({ page, api, context }) => {
  await page.clock.install();
  await openTokens(page);
  const token = await create(page, "Example");
  const isShown = async () => (await created(page).isVisible()) && (await page.locator("code").textContent()) === token;
  const refresh = async (time: string) => {
    await page.clock.fastForward(time);
    await returnToTab(page);
  };

  await api.createToken("WIDGET", "Other");
  await refresh("00:31");
  await expect(page.locator("li")).toHaveCount(4);
  expect(await isShown()).toBe(true);

  await refresh("25:00:00");
  await page.waitForTimeout(300);
  expect(await isShown()).toBe(true);

  await context.setOffline(true);
  await refresh("00:31");
  await expect(page.locator("[role=alert]").filter({ hasText: "Sammich cannot be reached." })).toBeVisible();
  expect(await isShown()).toBe(true);
  await context.setOffline(false);

  await withServerError(async () => {
    await refresh("00:31");
    await expect(page.locator("[role=alert]").filter({ hasText: "The server has a problem." })).toBeVisible();
  }, "access_token");
  expect(await isShown()).toBe(true);

  // The login would remove it for ever, so it waits.
  endSessions();
  const refused: number[] = [];
  page.on("response", (response) => response.status() === 401 && refused.push(401));
  await refresh("00:31");
  await expect.poll(() => refused.length).toBe(1);
  await refresh("00:31");
  await page.waitForTimeout(300);
  expect(await isShown()).toBe(true);
  await closeToken(page);
  await expect(page.getByText("Your session has ended. Log in again to continue.")).toBeVisible();
  await expect(page.getByLabel("Owner password")).toBeFocused();
  expect(await isOnPage(page, token)).toBe(false);
  expect(refused).toHaveLength(1);
});

test("the token is nowhere but on the screen", async ({ page, context }) => {
  await acceptCopying(page);
  const texts: string[] = [];
  page.on("console", (message) => texts.push(message.text()));
  page.on("pageerror", (error) => texts.push(String(error)));
  const requests: Request[] = [];
  page.on("request", (request) => requests.push(request));
  await openTokens(page);
  const token = await create(page, "Example");

  const search = async () => {
    const stored = await page.evaluate(async () => {
      const files: string[] = [];
      try {
        const folder = await navigator.storage.getDirectory();
        for await (const name of (folder as unknown as { keys: () => AsyncIterable<string> }).keys()) {
          files.push(name);
        }
      } catch {
        // Not every browser has it in a test.
      }
      return {
        lists: [localStorage.length, sessionStorage.length, (await indexedDB.databases()).length, (await caches.keys()).length],
        files,
        texts: [document.cookie, location.href, JSON.stringify(history.state), window.name, document.title],
      };
    });
    expect(stored.lists).toEqual([0, 0, 0, 0]);
    expect(stored.files).toEqual([]);
    const sent = await Promise.all(
      requests.map(async (request) =>
        [request.url(), JSON.stringify(await request.allHeaders()), request.postData() ?? ""].join(" "),
      ),
    );
    const all = [...texts, ...stored.texts, ...sent, JSON.stringify(await context.storageState())];
    // Without the prefix, so that a part of it would be found too.
    const secret = token.slice("sammich_".length);
    return all.some((text) => text.includes(secret) || text.includes(encodeURIComponent(token)) || text.includes(btoa(token)));
  };

  expect(await search()).toBe(false);
  await created(page).getByRole("button", { name: "Copy token" }).click();
  await expect(created(page).getByText("The token was copied.")).toBeVisible();
  expect(await search()).toBe(false);
  await closeToken(page);
  await revokeButton(page, "Example").click();
  await page.getByRole("button", { name: "Yes, revoke" }).click();
  await expect(page.locator("li")).toHaveCount(2);
  await page.reload();
  await expect(page.locator("li")).toHaveCount(2);
  expect(await search()).toBe(false);
  expect(requests.length).toBeGreaterThan(5);
});

test("copying puts exactly the token on the clipboard", async ({ page }) => {
  await acceptCopying(page);
  await openTokens(page);
  const token = await create(page, "Example");
  await created(page).getByRole("button", { name: "Copy token" }).click();
  await expect(created(page).getByText("The token was copied.")).toBeVisible();
  await closeToken(page);
  // As the user would do it, into an app that takes any text.
  await label(page).focus();
  await page.keyboard.press("ControlOrMeta+V");
  await expect.poll(async () => (await label(page).inputValue()) === token).toBe(true);
});

for (const clipboard of ["refuses", "does not exist"]) {
  test(`the token can be copied by hand if the clipboard ${clipboard}`, async ({ page }) => {
    if (clipboard === "refuses") {
      await refuseCopying(page);
    } else {
      await page.addInitScript(() => Object.defineProperty(navigator, "clipboard", { value: undefined }));
    }
    await openTokens(page);
    const token = await create(page, "Example");
    const selected = () => page.evaluate(() => getSelection()?.toString().trim());
    await created(page).getByRole("button", { name: "Copy token" }).click();
    await expect(created(page).getByText("This browser did not allow copying.")).toBeVisible();
    expect((await selected()) === token).toBe(true);
    // A single click on it selects all of it too.
    await page.evaluate(() => getSelection()?.removeAllRanges());
    await page.locator("code").click();
    expect((await selected()) === token).toBe(true);
  });
}

test("a stored token whose answer got lost causes a warning", async ({ page, api, apiRequests }) => {
  await openTokens(page);
  await loseAnswer(page);
  await label(page).fill("  Example  ");
  await createButton(page).click();
  await expect(warning(page)).toBeVisible();
  await expect(warning(page)).toContainText("Example");
  await expect(warning(page)).toBeFocused();
  // The list shows it, and the input stays.
  await expect(page.locator("li")).toHaveCount(3);
  await expectListToMatch(page, api);
  await expect(label(page)).toHaveValue("  Example  ");
  await page.waitForTimeout(500);
  expect(creations(apiRequests)).toHaveLength(1);

  await revokeButton(page, "Example").click();
  await page.getByRole("button", { name: "Yes, revoke" }).click();
  await expect(page.locator("li")).toHaveCount(2);
  await expect(warning(page)).toBeHidden();

  // Now the user sends it again.
  await createButton(page).click();
  await shownToken(page);
  await closeToken(page);
  await expectListToMatch(page, api);
});

test("the warning also comes if the list cannot be loaded", async ({ page, api, apiRequests }) => {
  await openTokens(page);
  await loseAnswer(page);
  await withoutRefresh(page, async () => {
    await label(page).fill("Example");
    await createButton(page).click();
    await expect(warning(page)).toBeVisible();
    await expect(page.getByText("You see an old list.")).toBeVisible();
    await expect(page.locator("li")).toHaveCount(2);
    expect(await api.tokens()).toHaveLength(3);
  });
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(page.locator("li")).toHaveCount(3);
  await expect(warning(page)).toBeVisible();
  await expectListToMatch(page, api);
  expect(creations(apiRequests)).toHaveLength(1);
});

test("an error 500 also causes the warning", async ({ page, api, apiRequests }) => {
  await openTokens(page);
  await withServerError(async () => {
    await label(page).fill("Example");
    await createButton(page).click();
    await expect(warning(page)).toBeVisible();
    await expect(page.getByText("You see an old list.")).toBeVisible();
  }, "access_token");
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(page.getByText("You see an old list.")).toBeHidden();
  await expectListToMatch(page, api);
  expect(creations(apiRequests)).toHaveLength(1);
});

test("a double click and a repeated Enter create and revoke one token", async ({ page, api, apiRequests, context }) => {
  await openTokens(page);
  apiRequests.length = 0;
  await label(page).fill("Clicked");
  await createButton(page).dblclick();
  await shownToken(page);
  await page.waitForTimeout(300);
  await closeToken(page);
  await label(page).fill("Entered");
  for (let i = 0; i < 10; i++) {
    await page.keyboard.press("Enter");
  }
  await shownToken(page);
  await page.waitForTimeout(300);
  expect(writes(apiRequests)).toHaveLength(2);
  await closeToken(page);
  await expectListToMatch(page, api);

  await revokeButton(page, "Clicked").click();
  await page.getByRole("button", { name: "Yes, revoke" }).dblclick();
  await expect(page.locator("li")).toHaveCount(3);
  await revokeButton(page, "Entered").focus();
  for (let i = 0; i < 5; i++) {
    await page.keyboard.press("Enter");
  }
  await page.getByRole("button", { name: "Yes, revoke" }).focus();
  for (let i = 0; i < 5; i++) {
    await page.keyboard.press("Enter");
  }
  await expect(page.locator("li")).toHaveCount(2);
  await page.waitForTimeout(300);
  expect(writes(apiRequests)).toHaveLength(4);

  // Without a connection, the first attempt fails before the second click or Enter.
  await context.setOffline(true);
  await label(page).fill("Offline");
  await createButton(page).dblclick();
  await expect(warning(page)).toBeVisible();
  await page.waitForTimeout(300);
  expect(writes(apiRequests)).toHaveLength(5);
  await label(page).focus();
  for (let i = 0; i < 10; i++) {
    await page.keyboard.press("Enter");
  }
  await page.waitForTimeout(300);
  expect(writes(apiRequests)).toHaveLength(6);
  await context.setOffline(false);
  expect(await api.tokens()).toHaveLength(2);
});

test("revoking asks first, and the token stops working", async ({ page, api, send, apiRequests }) => {
  await openTokens(page);
  const token = await create(page, "Example");
  await closeToken(page);
  const status = async () => (await send(token, "GET", "/api/v1/summary/today")).status();
  expect(await status()).toBe(200);
  apiRequests.length = 0;
  await revokeButton(page, "Example").click();
  const dialog = page.getByRole("dialog", { name: "Example" });
  await expect(dialog).toContainText(/Example.* stops working at once/);
  await dialog.getByRole("button", { name: "Keep access" }).click();
  await expect(dialog).toBeHidden();
  await expect(revokeButton(page, "Example")).toBeFocused();
  expect(writes(apiRequests)).toEqual([]);
  expect(await status()).toBe(200);

  await revokeButton(page, "Example").click();
  await dialog.getByRole("button", { name: "Yes, revoke" }).click();
  await expect(page.getByText(/Example.* was revoked\./)).toBeVisible();
  await expect(page.getByRole("heading", { name: "Tokens and logins" })).toBeFocused();
  expect(await status()).toBe(401);
  await expectListToMatch(page, api);
});

test("a token that was already revoked elsewhere", async ({ page, api }) => {
  await api.createToken("SHORTCUT", "Example");
  await openTokens(page);
  await revokeButton(page, "Example").click();
  await api.revokeToken((await api.tokens()).find(({ kind }) => kind === "SHORTCUT")!.id);
  await page.getByRole("button", { name: "Yes, revoke" }).click();
  await expect(page.getByText(/Example.* was already revoked, or it has ended\./)).toBeVisible();
  await expect(page.locator("li")).toHaveCount(2);
  await expect(page.getByRole("heading", { name: "Tokens and logins" })).toBeFocused();
  await expectListToMatch(page, api);
});

test("a revocation without an answer loads the list when the dialog closes", async ({ page, api }) => {
  await api.createToken("WIDGET", "Example");
  await openTokens(page);
  await loseAnswer(page);
  await revokeButton(page, "Example").click();
  await page.getByRole("button", { name: "Yes, revoke" }).click();
  await expect(page.getByRole("dialog").getByText("Sammich cannot be reached.")).toBeVisible();
  await page.getByRole("button", { name: "Keep access" }).click();
  await expect(page.locator("li")).toHaveCount(2);
  await expect(page.getByRole("heading", { name: "Tokens and logins" })).toBeFocused();
  await expectListToMatch(page, api);
});

test("revoking the own login leads to the login with a single 401", async ({ page, api, context }) => {
  await openTokens(page);
  const refused: number[] = [];
  page.on("response", (response) => response.status() === 401 && refused.push(401));
  // The newest login is that of the page, and the other one that of the test.
  await revokeButton(page, "Dashboard").first().click();
  await expect(page.getByText("It may be the one you are using now.")).toBeVisible();
  await page.getByRole("button", { name: "Yes, revoke" }).click();
  await expect(page.getByText("Your session has ended. Log in again to continue.")).toBeVisible();
  await expect(page.getByLabel("Owner password")).toBeFocused();
  await returnToTab(page);
  await page.waitForTimeout(300);
  expect(refused).toHaveLength(1);
  expect(await context.cookies()).toEqual([]);
  expect(await api.tokens()).toHaveLength(1);

  await submitPassword(page, ownerPassword());
  await expect(page).toHaveURL(/\/tokens$/);
  await expect(page.getByRole("heading", { name: "Tokens", exact: true })).toBeFocused();
  await expect(page.locator("li")).toHaveCount(2);
});

test("a session that ended elsewhere causes a single 401 when creating", async ({ page, apiRequests }) => {
  await openTokens(page);
  endSessions();
  apiRequests.length = 0;
  await label(page).fill("Example");
  await createButton(page).click();
  await expect(page.getByText("Your session has ended. Log in again to continue.")).toBeVisible();
  await page.waitForTimeout(300);
  expect(apiRequests).toHaveLength(1);
});

test("rejected labels are explained next to the field, and the input stays", async ({ page, api }) => {
  await openTokens(page);
  await page.getByRole("radio", { name: "Shortcut" }).check();
  for (const [text, message] of [
    ["", "Label is required."],
    ["   ", "Label is required."],
    ["x".repeat(101), "Label must have at most 100 characters."],
  ] as const) {
    await label(page).fill(text);
    await createButton(page).click();
    await expect(label(page)).toHaveAccessibleDescription(message);
    await expect(label(page)).toBeFocused();
    await expect(label(page)).toHaveValue(text);
    await expect(page.getByRole("radio", { name: "Shortcut" })).toBeChecked();
    // Nothing was created, and the page knows that.
    await expect(warning(page)).toBeHidden();
    // So that the next message cannot be the last one.
    await label(page).fill("Example");
  }
  expect(await api.tokens()).toHaveLength(2);
});

test("labels in other languages and with HTML are text", async ({ page, api }) => {
  await openTokens(page);
  for (const text of DIFFICULT_LABELS) {
    await create(page, text);
    await expect(created(page)).toContainText(text);
    await closeToken(page);
    await expect(page.locator("li").first().locator("bdi")).toHaveText(text);
    await page.locator("li").first().getByRole("button").click();
    await expect(page.getByRole("dialog").getByRole("heading")).toHaveText(text);
    await page.getByRole("button", { name: "Keep access" }).click();
  }
  await expectListToMatch(page, api);
  await expect(page).toHaveTitle("Tokens – Sammich");
  await expect(page.locator("main img, main b")).toHaveCount(0);
  const isTooWide = await page.evaluate(() => document.documentElement.scrollWidth > document.documentElement.clientWidth);
  expect(isTooWide).toBe(false);
});

test.describe("on a device in New York", () => {
  test.use({ timezoneId: "America/New_York" });
  test("times are those of the device", async ({ page, api }) => {
    await openTokens(page);
    const { createdAt } = (await api.tokens())[0]!;
    const time = new Intl.DateTimeFormat("en-US", { timeZone: "America/New_York", hour: "numeric", minute: "2-digit" });
    await expect(page.locator("li").first()).toContainText(time.format(new Date(createdAt)));
    await expect(page.getByText("Times are those of this device.")).toBeVisible();
  });
});
