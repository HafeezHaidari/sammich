import { blockAddress, endSessions, expect, openToday, returnToTab, submitPassword, test } from "./fixtures";
import { compose, ownerPassword } from "./stack";

test.beforeEach(({ api }) => void api);

test("logs in, survives a reload and logs out", async ({ page, context, apiRequests }) => {
  await openToday(page);
  await expect(page.getByRole("heading", { name: "Today", exact: true })).toBeFocused();
  const cookies = await context.cookies();
  expect(cookies).toHaveLength(1);
  expect(cookies[0]).toMatchObject({ httpOnly: true, secure: true, sameSite: "Strict" });

  await page.reload();
  await expect(page.getByText("As of")).toBeVisible();

  await page.getByRole("button", { name: "Log out" }).click();
  await expect(page.getByText("You are logged out.")).toBeVisible();
  expect(await context.cookies()).toHaveLength(0);
  expect((await apiRequests.at(-1)?.response())?.status()).toBe(204);

  await page.reload();
  await expect(page.getByLabel("Owner password")).toBeVisible();
});

test("leaves only the day in the browser's storage, and nothing in the address", async ({ page, api }) => {
  await openToday(page);
  const stored = await page.evaluate(async () => ({
    local: { ...localStorage },
    session: { ...sessionStorage },
    databases: await indexedDB.databases(),
    caches: await caches.keys(),
    cookies: document.cookie,
    history: JSON.stringify(history.state),
  }));
  // Only this one, see "Installation and offline use" in docs/ARCHITECTURE.md. offline.spec.ts also has the caches.
  const { local, history: state, ...others } = stored;
  expect(others).toEqual({ session: {}, databases: [], caches: [], cookies: "" });
  expect(Object.keys(local)).toEqual(["sammich.today"]);
  const { day, arrivedAt, ...rest } = JSON.parse(local["sammich.today"]!);
  expect(rest).toEqual({});
  expect(arrivedAt).toEqual(expect.any(Number));
  expect({ ...day, updatedAt: "" }).toEqual({ ...(await api.today()), updatedAt: "" });
  expect(JSON.stringify(local)).not.toContain(ownerPassword());
  expect(state).not.toContain(ownerPassword());
  expect(new URL(page.url())).toMatchObject({ pathname: "/", search: "", hash: "" });
});

test("password field is made for password managers", async ({ page }) => {
  await page.goto("/");
  const field = page.getByLabel("Owner password");
  await expect(field).toBeFocused();
  await expect(field).toHaveAttribute("type", "password");
  await expect(field).toHaveAttribute("autocomplete", "current-password");
  await expect(page.locator("form input[autocomplete=username]")).toHaveCount(1);
});

test("wrong password", async ({ page }) => {
  await page.goto("/");
  await submitPassword(page, "wrong example");
  await expect(page.getByRole("alert").filter({ hasText: "The password is wrong." })).toBeVisible();
  await expect(page.getByLabel("Owner password")).toBeFocused();

  await submitPassword(page, ownerPassword());
  await expect(page.getByText("As of")).toBeVisible();
});

test("blocked address sees the remaining time", async ({ page }) => {
  await page.goto("/");
  await blockAddress(page);
  await page.clock.install();
  await submitPassword(page, ownerPassword());
  const message = page.getByRole("alert").filter({ hasText: "Too many failed attempts from your network." });
  await expect(message).toContainText("Try again in 15 minutes.");

  await page.clock.fastForward("05:00");
  await expect(message).toContainText("Try again in 10 minutes.");
  await page.clock.fastForward("10:00");
  await expect(message).toContainText("You can try again now.");
});

test("ended session causes one failed request, then the login", async ({ page, apiRequests }) => {
  await page.clock.install();
  await openToday(page);
  endSessions();
  apiRequests.length = 0;

  await page.clock.fastForward("00:31");
  await returnToTab(page);
  await expect(page.getByText("Your session has ended. Log in again to continue.")).toBeVisible();
  await expect(page.getByText("As of")).toBeHidden();

  // Everything that causes requests on the today screen, and more than a day.
  await page.clock.fastForward("00:31");
  await returnToTab(page);
  await page.clock.fastForward("25:00:00");
  await returnToTab(page);
  await page.waitForTimeout(500);
  expect(apiRequests).toHaveLength(1);
  expect((await apiRequests[0]?.response())?.status()).toBe(401);

  await submitPassword(page, ownerPassword());
  await expect(page.getByText("As of")).toBeVisible();
  await expect(page.getByRole("heading", { name: "Today", exact: true })).toBeVisible();
});

test("an ended session is sent only once, however often the dashboard is opened", async ({ page, context, apiRequests }) => {
  await openToday(page);
  endSessions();
  apiRequests.length = 0;
  for (let visit = 0; visit < 12; visit++) {
    await page.goto(visit % 2 === 0 ? "/" : "/targets");
    await expect(page.getByLabel("Owner password")).toBeVisible();
  }
  const cookies = await Promise.all(apiRequests.map(async (request) => (await request.allHeaders()).cookie ?? ""));
  expect(cookies).toHaveLength(12);
  expect(cookies.map((cookie) => cookie.includes("__Host-sammich_session"))).toEqual([true, ...Array(11).fill(false)]);
  expect(await context.cookies()).toEqual([]);

  // Twelve failed attempts would have blocked the address.
  await submitPassword(page, ownerPassword());
  await expect(page.getByRole("heading", { name: "Current targets" })).toBeVisible();
});

test("stopped server, on the login and on the today screen", async ({ page }) => {
  test.setTimeout(120_000);
  await page.goto("/");
  await expect(page.getByLabel("Owner password")).toBeVisible();
  compose("kill", "app");
  try {
    await submitPassword(page, ownerPassword());
    await expect(page.getByRole("alert").filter({ hasText: "Sammich cannot be reached." })).toBeVisible();
  } finally {
    compose("up", "--detach", "--wait", "app");
  }
  await submitPassword(page, ownerPassword());
  await expect(page.getByText("As of")).toBeVisible();

  compose("kill", "app");
  try {
    await page.getByRole("button", { name: "Refresh" }).click();
    await expect(page.getByRole("alert").filter({ hasText: "Sammich cannot be reached." })).toBeVisible();
    await expect(page.getByText("Old data", { exact: true })).toBeVisible();
  } finally {
    compose("up", "--detach", "--wait", "app");
  }
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(page.getByText("Old data", { exact: true })).toBeHidden();
  await expect(page.getByRole("heading", { name: "Today", exact: true })).toBeFocused();
});

test("failed logout says so and can be repeated", async ({ page, context }) => {
  await openToday(page);
  await context.setOffline(true);
  await page.getByRole("button", { name: "Log out" }).click();
  await expect(page.getByRole("alert").filter({ hasText: "You are still logged in." })).toBeVisible();
  await expect(page.getByText("As of")).toBeVisible();

  await context.setOffline(false);
  await page.getByRole("button", { name: "Log out" }).click();
  await expect(page.getByText("You are logged out.")).toBeVisible();
  expect(await context.cookies()).toHaveLength(0);
});
