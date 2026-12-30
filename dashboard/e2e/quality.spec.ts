import { AxeBuilder } from "@axe-core/playwright";
import https from "node:https";
import { gunzipSync } from "node:zlib";
import { expect, FULL_DAY, openToday, TARGETS, test } from "./fixtures";
import { ownerPassword } from "./stack";
import { STATES } from "./states";

for (const { name, show } of STATES) {
  test(`accessibility of ${name}`, async ({ page, api }) => {
    await show(page, api);
    for (const colorScheme of ["light", "dark"] as const) {
      await page.emulateMedia({ colorScheme });
      const { violations } = await new AxeBuilder({ page }).analyze();
      expect(violations, colorScheme).toEqual([]);
    }

    const small = await page.locator("button, a, input:not([hidden])").evaluateAll((controls) =>
      controls
        .map((control) => ({ text: control.textContent, box: control.getBoundingClientRect() }))
        .filter(({ box }) => box.width < 44 || box.height < 44)
        .map(({ text }) => text),
    );
    expect(small).toEqual([]);

    // All sizes are in rem, so this has the same effect as the text size in the browser's settings.
    await page.evaluate(() => {
      document.documentElement.style.fontSize = "200%";
    });
    // Every one-line input scrolls when its text is long, so they are left out.
    const cut = await page.evaluate(() =>
      [document.documentElement, ...document.querySelectorAll("body *:not(input)")]
        .filter((element) => element.clientWidth > 0 && element.scrollWidth > element.clientWidth + 1)
        .map((element) => `${element.tagName} ${element.textContent?.slice(0, 40)}`),
    );
    expect(cut).toEqual([]);
    for (const control of await page.locator("button, a").all()) {
      await control.click({ trial: true });
    }
  });
}

test("everything works with the keyboard", async ({ page, api, browserName }) => {
  await api.log(FULL_DAY[2]!);
  // Like Safari, WebKit on macOS reaches buttons only with this combination.
  const tab = browserName === "webkit" && process.platform === "darwin" ? "Alt+Tab" : "Tab";
  await page.goto("/");
  await expect(page.getByLabel("Owner password")).toBeFocused();
  await page.keyboard.type(ownerPassword());
  await page.keyboard.press("Enter");
  await expect(page.getByRole("heading", { name: "Today" })).toBeFocused();

  await page.keyboard.press(tab);
  const logout = page.getByRole("button", { name: "Log out" });
  await expect(logout).toBeFocused();
  expect(await logout.evaluate((button) => getComputedStyle(button).outlineStyle)).toBe("solid");
  await page.keyboard.press(tab);
  await expect(page.getByRole("button", { name: "Refresh" })).toBeFocused();
  const refreshed = page.waitForResponse((response) => response.url().includes("/days/"));
  await page.keyboard.press("Enter");
  await refreshed;
  await page.keyboard.press(`Shift+${tab}`);
  await expect(logout).toBeFocused();
  await page.keyboard.press("Space");
  await expect(page.getByLabel("Owner password")).toBeFocused();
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

test("scripts of the today screen stay below 200 KB compressed", async ({ page, api }) => {
  void api;
  const urls = new Set<string>();
  page.on("request", (request) => {
    if (request.resourceType() === "script") {
      urls.add(request.url());
    }
  });
  await openToday(page);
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
