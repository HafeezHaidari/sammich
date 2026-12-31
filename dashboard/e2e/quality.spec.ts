import type { Locator, Page } from "@playwright/test";
import https from "node:https";
import path from "node:path";
import { gunzipSync } from "node:zlib";
import { checkAccessibility } from "./accessibility";
import {
  acceptCopying,
  addDays,
  answerAsApp,
  decisionButton,
  expect,
  FULL_DAY,
  loseAnswer,
  openConnect,
  openEntry,
  openHistory,
  openTargets,
  openToday,
  openTokens,
  registerApp,
  tabKey,
  TARGETS,
  test,
  waitUntilReady,
} from "./fixtures";
import { ownerPassword } from "./stack";
import { STATES } from "./states";

for (const { name, show } of STATES) {
  test(`accessibility of ${name}`, async ({ page, api }) => {
    await show(page, api);
    await checkAccessibility(page);
  });
}

/** Presses Tab until the control has the focus, because the parts of a date field differ between browsers. */
async function tabTo(page: Page, key: string, control: Locator): Promise<void> {
  for (let i = 0; i < 20; i++) {
    await page.keyboard.press(key);
    if (await control.evaluate((element) => element === document.activeElement)) {
      return;
    }
  }
  await expect(control).toBeFocused();
}

async function replaceWith(page: Page, text: string): Promise<void> {
  await page.keyboard.press("ControlOrMeta+A");
  await page.keyboard.type(text);
}

test("everything works with the keyboard", async ({ page, api, browserName }) => {
  await api.log(FULL_DAY[2]!);
  const tab = tabKey(browserName);
  await page.goto("/");
  await expect(page.getByLabel("Owner password")).toBeFocused();
  await page.keyboard.type(ownerPassword());
  await page.keyboard.press("Enter");
  await expect(page.getByRole("heading", { name: "Today", exact: true })).toBeFocused();
  // The controls below the day do not exist before.
  await expect(page.getByText("As of")).toBeVisible();

  // The bar with the links comes before the heading.
  const logout = page.getByRole("button", { name: "Log out" });
  await page.keyboard.press(`Shift+${tab}`);
  await expect(logout).toBeFocused();
  expect(await logout.evaluate((button) => getComputedStyle(button).outlineStyle)).toBe("solid");
  for (const name of ["Tokens", "Targets", "History", "Today"]) {
    await page.keyboard.press(`Shift+${tab}`);
    await expect(page.getByRole("link", { name, exact: true })).toBeFocused();
  }
  for (const name of ["History", "Targets", "Tokens"]) {
    await page.keyboard.press(tab);
    await expect(page.getByRole("link", { name, exact: true })).toBeFocused();
  }
  await page.keyboard.press(tab);
  await expect(logout).toBeFocused();
  await page.keyboard.press(tab);
  await expect(page.getByRole("link", { name: "Set targets" })).toBeFocused();
  await page.keyboard.press(tab);
  await expect(page.getByRole("button", { name: "Edit Banana" })).toBeFocused();
  await page.keyboard.press(tab);
  await expect(page.getByRole("button", { name: "Refresh" })).toBeFocused();
  const refreshed = page.waitForResponse((response) => response.url().includes("/days/"));
  await page.keyboard.press("Enter");
  await refreshed;
  for (let i = 0; i < 3; i++) {
    await page.keyboard.press(`Shift+${tab}`);
  }
  await expect(logout).toBeFocused();
  await page.keyboard.press("Space");
  await expect(page.getByLabel("Owner password")).toBeFocused();
});

test("editing and deleting work with the keyboard", async ({ page, api, browserName }) => {
  await api.log(FULL_DAY[0]!, FULL_DAY[2]!);
  const tab = tabKey(browserName);
  await openToday(page);
  const edit = page.getByRole("button", { name: "Edit Example Skyr" });
  await tabTo(page, tab, edit);
  await page.keyboard.press("Enter");
  const dialog = page.getByRole("dialog", { name: "Example Skyr" });
  const amount = dialog.getByLabel("Amount");
  await expect(amount).toBeFocused();

  // Escape closes without a change, and the focus returns.
  await page.keyboard.press("Escape");
  await expect(dialog).toBeHidden();
  await expect(edit).toBeFocused();

  // After an error, the field has the focus.
  await page.keyboard.press("Enter");
  await expect(amount).toBeFocused();
  await replaceWith(page, "20000");
  await tabTo(page, tab, dialog.getByRole("button", { name: "Save" }));
  await page.keyboard.press("Space");
  await expect(dialog.getByText("Amount must be at most")).toBeVisible();
  await expect(amount).toBeFocused();
  await replaceWith(page, "300");
  await page.keyboard.press("Enter");
  await expect(dialog).toBeHidden();
  await expect(page.getByText("300 g")).toBeVisible();
  await expect(edit).toBeFocused();

  await page.keyboard.press("Enter");
  const remove = dialog.getByRole("button", { name: "Delete entry" });
  await tabTo(page, tab, remove);
  await page.keyboard.press("Enter");
  await expect(dialog.getByText("This cannot be undone.")).toBeFocused();
  // Another Enter confirms nothing.
  await page.keyboard.press("Enter");
  await tabTo(page, tab, dialog.getByRole("button", { name: "Keep entry" }));
  await page.keyboard.press("Enter");
  await expect(remove).toBeFocused();
  await page.keyboard.press("Enter");
  await tabTo(page, tab, dialog.getByRole("button", { name: "Yes, delete" }));
  await page.keyboard.press("Enter");
  await expect(dialog).toBeHidden();
  await expect(page.getByRole("heading", { name: "Today", exact: true })).toBeFocused();
  await expect(page.getByRole("listitem")).toHaveCount(1);
  expect((await api.today()).entries).toMatchObject([{ name: "Banana" }]);
});

test("saving and deleting targets work with the keyboard", async ({ page, api, browserName }) => {
  const day = addDays((await api.today()).date, 5);
  await api.setTargets({ protein: 170, effectiveFrom: day });
  const tab = tabKey(browserName);
  await openTargets(page);
  const energy = page.getByLabel("Energy in kcal");
  const save = page.getByRole("button", { name: "Save targets" });
  await tabTo(page, tab, energy);
  await page.keyboard.type("500");
  await page.keyboard.press("Enter");
  await expect(page.getByText("Energy must be at least 800")).toBeVisible();
  await expect(energy).toBeFocused();
  await replaceWith(page, "2200");
  await tabTo(page, tab, save);
  await page.context().setOffline(true);
  await page.keyboard.press("Enter");
  const form = page.getByRole("region", { name: "Change targets" });
  await expect(form.getByText("Sammich cannot be reached.")).toBeVisible();
  await expect(save).toBeFocused();
  await page.context().setOffline(false);
  await page.keyboard.press("Enter");
  await expect(page.getByText("The targets were saved.")).toBeVisible();
  await expect(page.getByRole("region", { name: "Current targets" })).toContainText("2,200 kcal");
  await expect(save).toBeFocused();

  const remove = page.getByRole("button", { name: "Delete From" });
  await tabTo(page, `Shift+${tab}`, remove);
  await page.keyboard.press("Enter");
  await expect(page.getByText("Delete these upcoming targets?")).toBeFocused();
  await page.keyboard.press("Escape");
  await expect(page.getByRole("dialog")).toBeHidden();
  await expect(remove).toBeFocused();
  await page.keyboard.press("Enter");
  await tabTo(page, tab, page.getByRole("button", { name: "Yes, delete" }));
  await page.keyboard.press("Enter");
  await expect(page.getByText("None are planned.")).toBeVisible();
  await expect(page.getByRole("heading", { name: "Upcoming targets" })).toBeFocused();
  expect(await api.targets()).toMatchObject({ current: { kcal: 2200 }, upcoming: [] });
});

test("creating, copying and revoking a token work with the keyboard", async ({ page, api, browserName }) => {
  await acceptCopying(page);
  const tab = tabKey(browserName);
  await openTokens(page);
  const label = page.getByLabel("Label");
  await tabTo(page, tab, page.getByRole("radio", { name: "Widget" }));
  await page.keyboard.press("ArrowDown");
  await expect(page.getByRole("radio", { name: "Shortcut" })).toBeChecked();
  await page.keyboard.press("ArrowUp");
  await tabTo(page, tab, label);
  // After an error, the field has the focus.
  await page.keyboard.press("Enter");
  await expect(page.getByText("Label is required.")).toBeVisible();
  await expect(label).toBeFocused();
  await page.keyboard.type("iPhone widget");
  await page.keyboard.press("Enter");

  const created = page.getByRole("dialog", { name: "Your new token" });
  await expect(created.getByText("It is shown only once.")).toBeFocused();
  // Neither another Enter nor Escape does anything.
  await page.keyboard.press("Enter");
  for (let i = 0; i < 4; i++) {
    await page.keyboard.press("Escape");
  }
  await expect(created).toBeVisible();
  await expect(created.getByText("The token was copied.")).toBeHidden();
  const copy = created.getByRole("button", { name: "Copy token" });
  await tabTo(page, tab, copy);
  await page.keyboard.press("Enter");
  await expect(created.getByText("The token was copied.")).toBeVisible();
  await expect(copy).toBeFocused();
  await tabTo(page, tab, created.getByRole("button", { name: "Close" }));
  await page.keyboard.press("Space");
  await expect(created).toBeHidden();
  await expect(label).toBeFocused();
  await expect(label).toHaveValue("");

  // Without an answer, the warning has the focus, and Enter does nothing there.
  await loseAnswer(page);
  await page.keyboard.type("Example phone");
  await page.keyboard.press("Enter");
  await expect(page.getByText("may have been created that nobody has seen")).toBeFocused();
  await page.keyboard.press("Enter");
  await expect(page.getByRole("listitem")).toHaveCount(4);

  const revoke = page.getByRole("button", { name: "Revoke Example phone" });
  await tabTo(page, tab, revoke);
  await page.keyboard.press("Enter");
  const question = page.getByRole("dialog", { name: "Example phone" });
  await expect(question.getByText("This cannot be undone.")).toBeFocused();
  await page.keyboard.press("Enter");
  await page.keyboard.press("Escape");
  await expect(question).toBeHidden();
  await expect(revoke).toBeFocused();
  await page.keyboard.press("Enter");
  await tabTo(page, tab, question.getByRole("button", { name: "Yes, revoke" }));
  await page.keyboard.press("Enter");
  await expect(question).toBeHidden();
  await expect(page.getByRole("heading", { name: "Tokens and logins" })).toBeFocused();
  await expect(page.getByRole("listitem")).toHaveCount(3);
  expect((await api.tokens()).map((token) => token.label)).toEqual(["iPhone widget", "Dashboard", "Dashboard"]);
});

test("refusing and allowing an app work with the keyboard", async ({ page, api, browserName }) => {
  const tab = tabKey(browserName);
  const arrived = await answerAsApp(page);
  const heading = page.getByRole("heading", { name: "The access goes to app.example.org" });
  await page.goto((await registerApp(page)).authorizeUrl);
  await expect(page.getByLabel("Owner password")).toBeFocused();
  await page.keyboard.type(ownerPassword());
  await page.keyboard.press("Enter");
  await expect(heading).toBeFocused();
  await waitUntilReady(page);
  // Another Enter decides nothing.
  await page.keyboard.press("Enter");
  await page.keyboard.press(tab);
  await expect(decisionButton(page, "Refuse")).toBeFocused();
  await page.keyboard.press("Enter");
  await expect(page).toHaveTitle("Example App");
  expect(arrived.map((url) => url.searchParams.has("code"))).toEqual([false]);

  await page.goto((await registerApp(page)).authorizeUrl);
  await waitUntilReady(page);
  await decisionButton(page, "Refuse").focus();
  await page.keyboard.press(tab);
  await expect(decisionButton(page, "Allow")).toBeFocused();
  await page.keyboard.press("Space");
  await expect(page).toHaveTitle("Example App");
  expect(arrived.map((url) => url.searchParams.has("code"))).toEqual([false, true]);
  expect(await api.tokens()).toHaveLength(2);
});

test("no violation of the policy, error in the console or request to another origin", async ({ page, api, baseURL }) => {
  const problems: string[] = [];
  const failed: string[] = [];
  const origins = new Set<string>();
  await page.exposeFunction("reportViolation", (text: string) => problems.push(text));
  await page.addInitScript(() => {
    document.addEventListener("securitypolicyviolation", (event) => {
      (window as unknown as { reportViolation: (text: string) => void }).reportViolation(
        `${event.violatedDirective} ${event.blockedURI}`,
      );
    });
  });
  page.on("pageerror", (error) => problems.push(error.message));
  page.on("console", (message) => {
    // Browsers report every answer with an error status. No script can prevent that, so these are compared below.
    const status = /^Failed to load resource: the server responded with a status of (\d+)/.exec(message.text())?.[1];
    if (status) {
      failed.push(`${status} ${new URL(message.location().url).pathname}`);
    } else if (message.text() !== "Service Worker registration blocked by Playwright") {
      // That one is from the setting for these tests. offline.spec.ts looks at the console with a service worker.
      problems.push(`${message.type()} ${message.text()}`);
    }
  });
  const loaded = new Set<string>();
  page.on("request", (request) => {
    origins.add(new URL(request.url()).origin);
    // Without the hash that Next.js puts into the name.
    loaded.add(path.basename(new URL(request.url()).pathname).replace(/\..*(?=\.)/, ""));
  });

  await api.setTargets(TARGETS);
  await api.log(...FULL_DAY);
  await openToday(page);
  await page.reload();
  await expect(page.getByText("As of")).toBeVisible();
  // The browser does not know that there is no session until the server says so.
  expect(failed).toEqual(["401 /api/v1/summary/today"]);

  failed.length = 0;
  const entry = await openEntry(page, "Banana");
  await entry.getByRole("button", { name: "Delete entry" }).click();
  await entry.getByRole("button", { name: "Keep entry" }).click();
  await entry.getByLabel("Energy").fill("106");
  await entry.getByRole("button", { name: "Save" }).click();
  await expect(page.getByText("106 kcal")).toBeVisible();
  await page.getByRole("link", { name: "History", exact: true }).click();
  await page.getByRole("link", { name: "Previous week" }).click();
  await expect(page.getByRole("listitem")).toHaveCount(7);
  await page.getByRole("listitem").first().getByRole("link").click();
  await expect(page.getByText("Nothing is logged for this day.")).toBeVisible();
  await page.goto("/history?date=../tokens/example");
  await expect(page.getByText("This address is not valid.")).toBeVisible();
  expect(failed).toEqual([]);
  await page.getByRole("link", { name: "Targets", exact: true }).click();
  await page.getByLabel("Protein").fill("");
  await page.getByRole("button", { name: "Save targets" }).click();
  await expect(page.getByText("The targets were saved.")).toBeVisible();
  for (const label of ["Energy", "Carbs", "Fat"]) {
    await page.getByLabel(label).fill("");
  }
  await page.getByRole("button", { name: "Save targets" }).click();
  await expect(page.getByRole("dialog", { name: "Remove all targets?" })).toBeVisible();
  expect(new URL(page.url())).toMatchObject({ pathname: "/targets", search: "", hash: "" });
  expect(failed).toEqual([]);

  await page.goto("/tokens");
  await acceptCopying(page);
  await page.getByLabel("Label").fill("iPhone widget");
  await page.getByRole("button", { name: "Create token" }).click();
  await page.getByRole("button", { name: "Copy token" }).click();
  await expect(page.getByText("The token was copied.")).toBeVisible();
  await page.getByRole("button", { name: "Close" }).click();
  await page.getByRole("button", { name: "Revoke iPhone widget" }).click();
  await page.getByRole("button", { name: "Yes, revoke" }).click();
  await expect(page.getByText("was revoked.")).toBeVisible();
  expect(new URL(page.url())).toMatchObject({ pathname: "/tokens", search: "", hash: "" });
  expect(failed).toEqual([]);

  // This app is at the own address, so that only the page itself could load something from another one.
  await page.goto((await registerApp(page, { redirectUri: `${baseURL}/callback` })).authorizeUrl);
  await waitUntilReady(page);
  expect(failed).toEqual([]);
  await decisionButton(page, "Allow").click();
  await expect(page.getByRole("heading", { name: "Page not found" })).toBeVisible();
  expect(failed).toEqual(["404 /callback"]);

  failed.length = 0;
  await page.goto("/unknown");
  await expect(page.getByRole("heading", { name: "Page not found" })).toBeVisible();
  await page.getByRole("link", { name: "Go to today" }).click();
  await expect(page.getByText("As of")).toBeVisible();
  expect(failed.filter((failure) => failure !== "404 /unknown")).toEqual([]);

  expect(problems).toEqual([]);
  expect([...origins]).toEqual([baseURL]);
  for (const file of ["alata_latin.woff2", "instrument_sans_latin.woff2", "spline_sans_mono_latin.woff2", "layers.webp"]) {
    expect([...loaded]).toContain(file);
  }

  // Proves that the checks above would notice a violation.
  await page.evaluate(() => {
    const script = document.createElement("script");
    script.textContent = "document.title = 'injected'";
    document.body.append(script);
  });
  await expect.poll(() => problems.join()).toContain("script-src");
  await expect(page).toHaveTitle("Sammich");
});

for (const [name, open] of [
  ["today screen", openToday],
  ["history", openHistory],
  ["targets page", openTargets],
  ["tokens page", openTokens],
  ["page for agreeing", openConnect],
] as const) {
  test(`scripts of the ${name} stay below 200 KB compressed`, async ({ page, api }) => {
    void api;
    const urls = new Set<string>();
    page.on("request", (request) => {
      if (request.resourceType() === "script") {
        urls.add(request.url());
      }
    });
    await open(page);
    expect(urls.size).toBeGreaterThan(0);
    let total = 0;
    for (const url of urls) {
      const body = await download(url);
      // Fails if the server did not compress it.
      expect(gunzipSync(body).length).toBeGreaterThan(body.length);
      total += body.length;
    }
    test.info().annotations.push({ type: "scripts", description: `${urls.size} files, ${total} bytes` });
    expect(total).toBeLessThan(200_000);
  });
}

/** The bytes as they are sent. */
function download(url: string): Promise<Buffer> {
  return new Promise((resolve, reject) => {
    https
      .get(url, { rejectUnauthorized: false, headers: { "accept-encoding": "gzip" } }, (response) => {
        const parts: Buffer[] = [];
        response.on("data", (part: Buffer) => parts.push(part));
        response.on("end", () => resolve(Buffer.concat(parts)));
      })
      .on("error", reject);
  });
}
