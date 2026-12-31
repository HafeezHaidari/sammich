import type { APIResponse, Page, Request } from "@playwright/test";
import {
  answerAsApp,
  APP_ADDRESS,
  type AppRequest,
  blockAddress,
  decide,
  decisionButton,
  endSessions,
  expect,
  loseDecision,
  openConnect,
  openTokens,
  reconnectInVain,
  registerApp,
  returnToTab,
  submitPassword,
  test as base,
  waitUntilReady,
  withServerError,
} from "./fixtures";
import { ADDRESS_HEADER, BASE_URL, ownerPassword, query, sql } from "./stack";
import { DIFFICULT_APPS } from "./states";

/*
 * Codes, tokens and the addresses that have them must never be in the output of the tests. So they are compared to true
 * or false.
 */

type Exchange = (app: AppRequest, code: string) => Promise<string>;

const test = base.extend<{ exchange: Exchange; callMcp: (token: string) => Promise<APIResponse> }>({
  /** What the server of the app does: it has neither the browser nor its cookies. Returns the token. */
  exchange: async ({ playwright, address }, provide) => {
    const context = await playwright.request.newContext({
      baseURL: BASE_URL,
      ignoreHTTPSErrors: true,
      extraHTTPHeaders: { [ADDRESS_HEADER]: address },
    });
    await provide(async ({ clientId, redirectUri, verifier }, code) => {
      const response = await context.post("/oauth/token", {
        form: {
          grant_type: "authorization_code",
          client_id: clientId,
          redirect_uri: redirectUri,
          code_verifier: verifier,
          code,
        },
      });
      expect(response.status()).toBe(200);
      return (await response.json()).access_token;
    });
    await context.dispose();
  },
  callMcp: async ({ playwright, address }, provide) => {
    const context = await playwright.request.newContext({
      baseURL: BASE_URL,
      ignoreHTTPSErrors: true,
      extraHTTPHeaders: { [ADDRESS_HEADER]: address, Accept: "application/json, text/event-stream" },
    });
    await provide((token) =>
      context.post("/mcp", {
        headers: { Authorization: `Bearer ${token}` },
        data: { jsonrpc: "2.0", id: 1, method: "tools/list" },
      }),
    );
    await context.dispose();
  },
});

test.beforeEach(({ api }) => void api);

const ENDED = "This request does not exist, has expired, or was already decided. Start again in the app.";
const UNKNOWN_ID = "00000000-0000-4000-8000-000000000000";

const decisions = (requests: Request[]) =>
  requests.filter((request) => request.method() === "POST" && request.url().includes("/connections/"));
const connections = (requests: Request[]) => requests.filter((request) => request.url().includes("/connections/"));

/** Requests that wait for a decision. */
const waiting = () => query("SELECT id FROM oauth_request");

/** The end of a request, whatever the reason: always the same text, and nothing to click. */
async function expectEnded(page: Page): Promise<void> {
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("There is nothing to decide");
  await expect(page.locator("main .card")).toHaveText(`There is nothing to decide${ENDED}`);
  await expect(page.locator("button, a, input")).toHaveCount(0);
}

async function expectUndecided(page: Page): Promise<void> {
  await expect(decisionButton(page, "Allow")).toBeVisible();
  await expect(decisionButton(page, "Refuse")).toBeVisible();
  expect(waiting()).toHaveLength(1);
}

for (const isLoggedIn of [false, true]) {
  test(`an app connects ${isLoggedIn ? "with an existing session" : "after a login"}`, async ({
    page,
    api,
    apiRequests,
    exchange,
    callMcp,
  }) => {
    const arrived = await answerAsApp(page);
    if (isLoggedIn) {
      await openTokens(page);
    }
    const app = await registerApp(page);
    // The way comes from another website, so the browser does not send the cookie with the first request.
    await page.goto("https://app.example.org/start");
    apiRequests.length = 0;
    await page.evaluate((url) => location.assign(url), app.authorizeUrl);
    if (!isLoggedIn) {
      await expect(page.getByRole("heading", { level: 1 })).toHaveText("An app asks for access");
      await expect(page.getByText("Log in to Sammich to decide about it")).toBeVisible();
      await submitPassword(page, ownerPassword());
    }
    await expect(page.getByRole("heading", { level: 1 })).toContainText("The access goes to app.example.org");
    await expect(page.getByText("Example App")).toBeVisible();
    await expect(page.getByText("This name is not proven.")).toBeVisible();
    await expect(page.getByLabel("Owner password")).toHaveCount(0);
    await expect(page.locator("nav, a")).toHaveCount(0);
    await decide(page, "Allow");
    await expect(page).toHaveTitle("Example App");

    expect(connections(apiRequests).map((request) => request.method())).toEqual([
      ...(isLoggedIn ? ["GET"] : ["GET", "GET"]),
      "POST",
    ]);
    expect(arrived).toHaveLength(1);
    const answer = arrived[0]!.searchParams;
    expect([...answer.keys()].sort()).toEqual(["code", "iss", "state"]);
    expect(answer.get("state") === app.state).toBe(true);
    expect(answer.get("iss")).toBe(BASE_URL);
    const token = await exchange(app, answer.get("code")!);
    expect((await callMcp(token)).status()).toBe(200);

    const listed = (await api.tokens()).filter(({ kind }) => kind === "ASSISTANT");
    expect(listed).toMatchObject([{ label: "Example App (app.example.org)" }]);
    await page.goto("/tokens");
    const item = page.getByRole("listitem").filter({ hasText: "Example App (app.example.org)" });
    await expect(item).toContainText("AI app");
    await item.getByRole("button", { name: "Revoke" }).click();
    await page.getByRole("button", { name: "Yes, revoke" }).click();
    await expect(page.getByText("was revoked.")).toBeVisible();
    expect((await callMcp(token)).status()).toBe(401);
  });
}

test("a refused app gets an error and no access", async ({ page, api, apiRequests }) => {
  const arrived = await answerAsApp(page);
  const app = await openConnect(page);
  await decide(page, "Refuse");
  await expect(page).toHaveTitle("Example App");
  expect(decisions(apiRequests).map((request) => request.postData())).toEqual(['{"allow":false}']);
  expect(arrived).toHaveLength(1);
  const answer = arrived[0]!.searchParams;
  expect(answer.get("error")).toBe("access_denied");
  expect(answer.has("code")).toBe(false);
  expect(answer.get("state") === app.state).toBe(true);
  expect(answer.get("iss")).toBe(BASE_URL);
  expect(query("SELECT count(*) FROM oauth_code")).toEqual(["0"]);
  expect((await api.tokens()).map(({ kind }) => kind)).toEqual(["SESSION", "SESSION"]);
});

test("an address without exactly one valid ID sends nothing", async ({ page, api, apiRequests }) => {
  await openTokens(page);
  const { id } = (await api.tokens())[0]!;
  apiRequests.length = 0;
  for (const search of [
    "",
    "?request",
    "?request=",
    `?request=${UNKNOWN_ID}&request=${UNKNOWN_ID}`,
    `?request=${UNKNOWN_ID}&request=`,
    "?request=example",
    "?request=1-1-1-1-1",
    `?request=${UNKNOWN_ID}0`,
    `?request=%20${UNKNOWN_ID}`,
    `?request=../tokens/${id}`,
    `?request=..%2Ftokens%2F${id}`,
    `?request=%2e%2e%2ftokens%2f${id}`,
    `?request=%252e%252e%252ftokens%252f${id}`,
    `?request=..%5Ctokens%5C${id}`,
    `?request=${UNKNOWN_ID}/../../tokens/${id}`,
  ]) {
    await page.goto(`/connect${search}`);
    await expectEnded(page);
  }
  await page.waitForLoadState("networkidle");
  expect(apiRequests).toEqual([]);
});

test("a request that is unknown, has expired or was decided has nothing to decide", async ({ page, apiRequests }) => {
  const arrived = await answerAsApp(page);
  await page.goto(`/connect?request=${UNKNOWN_ID}`);
  await submitPassword(page, ownerPassword());
  await expectEnded(page);

  await page.goto((await registerApp(page)).authorizeUrl);
  await expect(decisionButton(page, "Allow")).toBeVisible();
  sql("UPDATE oauth_request SET expires_at = now()");
  await page.reload();
  await expectEnded(page);
  sql("DELETE FROM oauth_request");

  for (const decision of ["Allow", "Refuse"] as const) {
    await page.goto((await registerApp(page)).authorizeUrl);
    const address = page.url();
    await decide(page, decision);
    await expect(page).toHaveTitle("Example App");
    await page.goto(address);
    await expectEnded(page);
  }
  expect(arrived).toHaveLength(2);
  expect(decisions(apiRequests)).toHaveLength(2);
});

for (const decision of ["Allow", "Refuse"] as const) {
  test(`a request that ends while the page is open has nothing to decide: ${decision}`, async ({ page, apiRequests }) => {
    const arrived = await answerAsApp(page);
    await openConnect(page);
    sql("UPDATE oauth_request SET expires_at = now()");
    await decide(page, decision);
    await expectEnded(page);
    await expect(page.getByRole("heading", { level: 1 })).toBeFocused();
    await returnToTab(page);
    await page.waitForTimeout(300);
    expect(decisions(apiRequests)).toHaveLength(1);
    expect(arrived).toHaveLength(0);
  });
}

test("a repeated Enter in the login decides nothing", async ({ page, apiRequests }) => {
  await page.goto((await registerApp(page)).authorizeUrl);
  await page.getByLabel("Owner password").fill(ownerPassword());
  for (let i = 0; i < 20; i++) {
    await page.keyboard.press("Enter");
  }
  await waitUntilReady(page);
  await expect(page.getByRole("heading", { level: 1 })).toBeFocused();
  for (let i = 0; i < 5; i++) {
    await page.keyboard.press("Enter");
    await page.keyboard.press("Space");
  }
  await page.waitForTimeout(300);
  expect(decisions(apiRequests)).toEqual([]);
  await expectUndecided(page);
});

test("a double click on the button of the login decides nothing, wherever it hits", async ({ page, apiRequests }) => {
  await page.goto((await registerApp(page)).authorizeUrl);
  await page.getByLabel("Owner password").fill(ownerPassword());
  // As soon as they are there, both buttons are clicked, as if they were where the button of the login was.
  await page.evaluate(() => {
    const clicked = new Set<Element>();
    new MutationObserver(() => {
      for (const button of document.querySelectorAll("button")) {
        if (["Allow", "Refuse"].includes(button.textContent) && !clicked.has(button)) {
          clicked.add(button);
          button.click();
          setTimeout(() => button.click(), 500);
          document.title = `clicked ${clicked.size}`;
        }
      }
    }).observe(document.body, { childList: true, subtree: true });
  });
  await page.getByRole("button", { name: "Log in" }).dblclick();
  await waitUntilReady(page);
  await expect(page).toHaveTitle("clicked 2");
  await page.waitForTimeout(300);
  expect(decisions(apiRequests)).toEqual([]);
  await expectUndecided(page);
});

test("a click right after the window came back decides nothing", async ({ page, apiRequests }) => {
  await openConnect(page);
  await waitUntilReady(page);
  // A stranger's window over this one can close between the two clicks of a double click.
  for (const event of ["focus", "visibilitychange"]) {
    await page.evaluate((type) => {
      (type === "focus" ? window : document).dispatchEvent(new Event(type));
      [...document.querySelectorAll("button")].find((button) => button.textContent === "Allow")!.click();
    }, event);
    await expect(decisionButton(page, "Allow")).toHaveAttribute("aria-disabled", "true");
    await waitUntilReady(page);
  }
  expect(decisions(apiRequests)).toEqual([]);
  await expectUndecided(page);
});

test("a double click and a repeated Enter send one decision", async ({ page, apiRequests }) => {
  const arrived = await answerAsApp(page, 204);
  await openConnect(page);
  await waitUntilReady(page);
  await decisionButton(page, "Allow").dblclick();
  await expect(page.getByRole("heading", { name: "You have allowed the access" })).toBeFocused();
  await page.waitForTimeout(300);
  expect(decisions(apiRequests)).toHaveLength(1);
  expect(arrived).toHaveLength(1);

  await page.goto((await registerApp(page)).authorizeUrl);
  await waitUntilReady(page);
  await decisionButton(page, "Allow").focus();
  for (let i = 0; i < 10; i++) {
    await page.keyboard.press("Enter");
  }
  await expect(page.getByRole("heading", { name: "You have allowed the access" })).toBeFocused();
  await page.waitForTimeout(300);
  expect(decisions(apiRequests)).toHaveLength(2);
  expect(arrived).toHaveLength(2);
});

test("a decision whose answer got lost is not sent again", async ({ page, api, apiRequests }) => {
  await page.clock.install();
  const arrived = await answerAsApp(page);
  await openConnect(page);
  await loseDecision(page);
  await page.clock.fastForward("00:02");
  await decide(page, "Allow");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("No clear answer came from the server");
  await expect(page.getByRole("heading", { level: 1 })).toBeFocused();
  await expect(page.locator("main")).toContainText("Start again in the app.");
  await expect(page.locator("button, a")).toHaveCount(0);
  expect(query("SELECT count(*) FROM oauth_code")).toEqual(["1"]);

  apiRequests.length = 0;
  await page.clock.fastForward("00:31");
  await returnToTab(page);
  await page.waitForTimeout(300);
  expect(apiRequests).toEqual([]);
  expect(arrived).toEqual([]);
  expect((await api.tokens()).map(({ kind }) => kind)).toEqual(["SESSION", "SESSION"]);
  await page.reload();
  await expectEnded(page);
});

test("without a connection or with an error 500, a decision is not sent again", async ({ page, context, apiRequests }) => {
  await openConnect(page);
  await waitUntilReady(page);
  await context.setOffline(true);
  await decide(page, "Allow");
  await expect(page.getByText("The connection to Sammich was lost.")).toBeVisible();
  await expect(page.locator("button, a")).toHaveCount(0);
  await context.setOffline(false);
  expect(decisions(apiRequests)).toHaveLength(1);

  await page.reload();
  await waitUntilReady(page);
  await withServerError(async () => {
    await decide(page, "Refuse");
    await expect(page.getByText("The server has a problem.")).toBeVisible();
  }, "oauth_request");
  await expect(page.locator("main")).toContainText("Start again in the app.");
  await expect(page.locator("button, a")).toHaveCount(0);
  await page.waitForTimeout(300);
  expect(decisions(apiRequests)).toHaveLength(2);
});

test("a session that ended leads to the login and back to the undecided request", async ({ page, apiRequests }) => {
  const arrived = await answerAsApp(page);
  await openConnect(page);
  const address = page.url();
  await waitUntilReady(page);
  endSessions();
  apiRequests.length = 0;
  await decide(page, "Allow");
  await expect(page.getByText("Your session has ended. Log in again to continue.")).toBeVisible();
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("An app asks for access");
  await expect(page.getByLabel("Owner password")).toBeFocused();
  expect(apiRequests).toHaveLength(1);
  expect(arrived).toEqual([]);

  await submitPassword(page, ownerPassword());
  await expect(page.getByRole("heading", { level: 1 })).toContainText("app.example.org");
  await expect(page.getByRole("heading", { level: 1 })).toBeFocused();
  expect(page.url() === address).toBe(true);
  await waitUntilReady(page);
  await expectUndecided(page);
  expect(decisions(apiRequests)).toHaveLength(1);
  await decide(page, "Allow");
  await expect(page).toHaveTitle("Example App");
  expect(arrived.map((url) => url.searchParams.has("code"))).toEqual([true]);
});

test("a blocked address is explained when deciding and when loading", async ({ page, apiRequests }) => {
  await openConnect(page);
  await blockAddress(page);
  endSessions();
  await decide(page, "Allow");
  const message = page.getByRole("alert").filter({ hasText: "Too many failed attempts from your network." });
  await expect(message).toContainText("Try again in 15 minutes.");
  // The server has refused it, so the request is still undecided.
  await expectUndecided(page);
  expect(decisions(apiRequests)).toHaveLength(1);

  await submitSessionAgain(page);
  endSessions();
  await page.reload();
  await expect(message).toContainText("Try again in 15 minutes.");
  await expect(page.getByRole("button")).toHaveText(["Try again"]);
});

/** The answer 429 has removed the cookie. A login is blocked, so the test makes a session from another address. */
async function submitSessionAgain(page: Page): Promise<void> {
  const response = await page.request.post("/api/v1/auth/login", {
    data: { password: ownerPassword() },
    headers: { [ADDRESS_HEADER]: "2001:db8:ffff:ffff::1" },
  });
  expect(response.status()).toBe(200);
}

test("errors when loading are explained and can be tried again", async ({ page, context }) => {
  const { authorizeUrl } = await registerApp(page);
  await page.goto(authorizeUrl);
  await withServerError(async () => {
    await submitPassword(page, ownerPassword());
    await expect(page.getByRole("alert").filter({ hasText: "The server has a problem." })).toBeVisible();
  }, "oauth_request");
  await expect(page.getByRole("button")).toHaveText(["Try again"]);
  await context.setOffline(true);
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(page.getByRole("alert").filter({ hasText: "Sammich cannot be reached." })).toBeVisible();
  await reconnectInVain(page);
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(page.getByRole("heading", { level: 1 })).toContainText("app.example.org");
  await expect(page.getByRole("heading", { level: 1 })).toBeFocused();
  await expectUndecided(page);
});

for (const decision of ["Allow", "Refuse"] as const) {
  test(`going back never offers the decision again: ${decision}`, async ({ page, apiRequests }) => {
    const arrived = await answerAsApp(page);
    const app = await registerApp(page);
    await page.goto("https://app.example.org/start");
    await page.evaluate((url) => location.assign(url), app.authorizeUrl);
    await submitPassword(page, ownerPassword());
    const length = await page.evaluate(() => history.length);
    await decide(page, decision);
    await expect(page).toHaveURL(/\/callback/);
    // The answer has taken the place of the page, so there is no way back to it.
    expect(await page.evaluate(() => history.length)).toBe(length);
    await page.goBack();
    expect(new URL(page.url()).pathname).toBe("/start");
    await page.goForward();
    expect(new URL(page.url()).pathname).toBe("/callback");
    expect(arrived.length).toBeGreaterThan(0);
    expect(decisions(apiRequests)).toHaveLength(1);
  });

  test(`a page that stays or that the browser has kept says what was decided: ${decision}`, async ({
    page,
    apiRequests,
  }) => {
    await page.clock.install();
    await answerAsApp(page, 204);
    await openConnect(page);
    await page.clock.fastForward("00:02");
    await decide(page, decision);
    const heading = page.getByRole("heading", { level: 1 });
    await expect(heading).toHaveText(decision === "Allow" ? "You have allowed the access" : "You have refused the access");
    await expect(heading).toBeFocused();
    apiRequests.length = 0;
    // Playwright turns the cache for going back off, so this is what the page would notice.
    await page.evaluate(() => {
      dispatchEvent(new PageTransitionEvent("pagehide", { persisted: true }));
      dispatchEvent(new PageTransitionEvent("pageshow", { persisted: true }));
    });
    await page.clock.fastForward("00:31");
    await returnToTab(page);
    await page.waitForTimeout(300);
    await expect(heading).toHaveText(decision === "Allow" ? "You have allowed the access" : "You have refused the access");
    await expect(page.locator("button, a")).toHaveCount(0);
    expect(apiRequests).toEqual([]);
    await page.reload();
    await expectEnded(page);
  });
}

test("the code is nowhere in the page, its storage or the console", async ({ page, context }) => {
  const texts: string[] = [];
  const places: string[] = [];
  page.on("console", (message) => {
    texts.push(message.text());
    places.push(new URL(message.location().url).pathname);
  });
  page.on("pageerror", (error) => texts.push(String(error)));
  const arrived = await answerAsApp(page, 204);
  await openConnect(page);
  const id = new URL(page.url()).searchParams.get("request")!;
  await decide(page, "Allow");
  await expect(page.getByRole("heading", { name: "You have allowed the access" })).toBeVisible();
  await expect.poll(() => arrived.length).toBe(1);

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
      page: [document.documentElement.outerHTML, document.body.innerText, document.title, window.name, document.cookie],
      history: [JSON.stringify(history.state), location.href],
    };
  });
  expect(stored.lists).toEqual([0, 0, 0, 0]);
  expect(stored.files).toEqual([]);
  const code = arrived[0]!.searchParams.get("code")!;
  expect(code.length).toBeGreaterThan(20);
  const everything = [...texts, ...stored.page, ...stored.history, JSON.stringify(await context.storageState())];
  for (const secret of [code, arrived[0]!.href, APP_ADDRESS, encodeURIComponent(APP_ADDRESS)]) {
    expect(everything.some((text) => text.includes(secret))).toBe(false);
  }
  // The ID is only in the address, and in what the browser and Next.js keep about it.
  expect(stored.page.some((text) => text.includes(id))).toBe(false);
  expect(texts.some((text) => text.includes(id))).toBe(false);
  // Browsers report the 401 before the login themselves, with its address. No script can prevent that.
  expect(places.map((place) => place.replace(id, "<id>"))).toEqual(["/api/v1/connections/<id>"]);
});

for (const [name, options] of Object.entries(DIFFICULT_APPS)) {
  test(`an app with ${name} is shown as text`, async ({ page }) => {
    const app = await openConnect(page, options);
    const { hostname } = new URL(app.redirectUri);
    const host = page.locator("h1 > span").last();
    await expect(host).toHaveText(hostname, { useInnerText: true });
    if ("redirectUri" in options && name === "long-host") {
      expect(hostname).toHaveLength(253);
    }
    const appName = "name" in options ? options.name : "Example App";
    if (appName === null) {
      await expect(page.getByText("calls itself")).toHaveCount(0);
      await expect(page.locator("bdi")).toHaveCount(0);
    } else {
      // Only the name, below its own label. In the heading is only the host.
      await expect(page.locator("bdi")).toHaveText([appName]);
      await expect(page.locator("div:has(> p > bdi)")).toHaveText(
        `The app calls itself${appName}This name is not proven. Every app can choose any name.`,
      );
      expect(await page.locator("h1").textContent()).not.toContain(appName);
    }
    await expect(page).toHaveTitle("Connect an app – Sammich");
    await expect(page.locator("main img, main b")).toHaveCount(0);

    for (const size of ["100%", "200%"]) {
      const problems = await page.evaluate((fontSize) => {
        document.documentElement.style.fontSize = fontSize;
        const found: string[] = [];
        for (const element of [document.documentElement, ...document.querySelectorAll("body *")]) {
          if (element.clientWidth > 0 && element.scrollWidth > element.clientWidth + 1) {
            found.push(`cut: ${element.tagName}`);
          }
        }
        // The host has the largest text, also compared with the brand.
        const span = document.querySelector("h1 > span:last-child")!;
        const sizeOf = (element: Element) => Number.parseFloat(getComputedStyle(element).fontSize);
        for (const element of document.querySelectorAll("body *")) {
          const hasText = [...element.childNodes].some((node) => node.nodeType === Node.TEXT_NODE && node.textContent!.trim());
          if (hasText && element !== span && element.checkVisibility() && sizeOf(element) >= sizeOf(span)) {
            found.push(`as large as the host: ${element.tagName}`);
          }
        }
        // Every character of the host is inside of the card.
        const range = document.createRange();
        range.selectNodeContents(span);
        const card = document.querySelector("main .card")!.getBoundingClientRect();
        for (const box of range.getClientRects()) {
          if (box.left < card.left || box.right > card.right) {
            found.push("host outside of the card");
          }
        }
        return found;
      }, size);
      expect(problems, size).toEqual([]);
    }
  });
}

test("only an address of this device causes the warning", async ({ page }) => {
  const warning = page.getByText("This is a program on this device");
  await openConnect(page);
  await expect(warning).toHaveCount(0);
  for (const [redirectUri, isThisDevice] of [
    ["http://localhost:3118/callback", true],
    ["http://127.0.0.1:3118/callback", true],
    ["http://[::1]:3118/callback", true],
    ["https://localhost/callback", true],
    ["https://localhost.example.org/callback", false],
    ["https://127.0.0.1.example.org/callback", false],
  ] as const) {
    await page.goto((await registerApp(page, { redirectUri })).authorizeUrl);
    await expect(page.locator("h1 > span").last()).toHaveText(new URL(redirectUri).hostname);
    await expect(warning).toHaveCount(isThisDevice ? 1 : 0);
  }
});
