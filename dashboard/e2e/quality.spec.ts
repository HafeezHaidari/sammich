import type { Locator, Page } from "@playwright/test";
import https from "node:https";
import { gunzipSync } from "node:zlib";
import { checkAccessibility } from "./accessibility";
import { addDays, expect, FULL_DAY, openEntry, openTargets, openToday, TARGETS, test } from "./fixtures";
import { ownerPassword } from "./stack";
import { STATES } from "./states";

for (const { name, show } of STATES) {
  test(`accessibility of ${name}`, async ({ page, api }) => {
    await show(page, api);
    await checkAccessibility(page);
  });
}

/** Like Safari, WebKit on macOS reaches buttons only with this combination. */
const tabKey = (browserName: string) =>
  browserName === "webkit" && process.platform === "darwin" ? "Alt+Tab" : "Tab";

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
  await expect(page.getByRole("heading", { name: "Today" })).toBeFocused();
  // The controls below the day do not exist before.
  await expect(page.getByText("As of")).toBeVisible();

  await page.keyboard.press(tab);
  await expect(page.getByRole("link", { name: "Targets", exact: true })).toBeFocused();
  await page.keyboard.press(tab);
  const logout = page.getByRole("button", { name: "Log out" });
  await expect(logout).toBeFocused();
  expect(await logout.evaluate((button) => getComputedStyle(button).outlineStyle)).toBe("solid");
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
  await expect(page.getByRole("heading", { name: "Today" })).toBeFocused();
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
    } else {
      problems.push(`${message.type()} ${message.text()}`);
    }
  });
  page.on("request", (request) => origins.add(new URL(request.url()).origin));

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

  await page.goto("/unknown");
  await expect(page.getByRole("heading", { name: "Page not found" })).toBeVisible();
  await page.getByRole("link", { name: "Go to today" }).click();
  await expect(page.getByText("As of")).toBeVisible();
  expect(failed.filter((failure) => failure !== "404 /unknown")).toEqual([]);

  expect(problems).toEqual([]);
  expect([...origins]).toEqual([baseURL]);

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
  ["targets page", openTargets],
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
