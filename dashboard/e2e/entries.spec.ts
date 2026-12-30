import type { Page, Request } from "@playwright/test";
import type { Day } from "../src/lib/api";
import { checkAccessibility } from "./accessibility";
import {
  addDays,
  type Api,
  dailyStack,
  endSessions,
  expect,
  FULL_DAY,
  loseAnswer,
  openEntry,
  openToday,
  returnToTab,
  TARGETS,
  test,
  usDate,
  withoutRefresh,
  withServerError,
} from "./fixtures";
import { query, sql } from "./stack";

const SKYR = FULL_DAY[0]!;
const BANANA = FULL_DAY[2]!;

const save = (page: Page) => page.getByRole("dialog").getByRole("button", { name: "Save" }).click();
const changes = (requests: Request[]) => requests.filter((request) => ["PATCH", "DELETE"].includes(request.method()));

/** Compares every entry and the consumed values with what the API says afterwards. */
async function expectScreenToMatch(page: Page, api: Api): Promise<Day> {
  const day = await api.today();
  const number = (value: number) => new Intl.NumberFormat("en-US").format(value);
  const time = (instant: string) =>
    new Intl.DateTimeFormat("en-US", { timeZone: day.timezone, hour: "numeric", minute: "2-digit" }).format(
      new Date(instant),
    );
  await expect(page.getByRole("listitem")).toHaveText(
    day.entries.map(
      (entry) =>
        `${entry.name}${time(entry.eatenAt)}` +
        (entry.amount === null ? "" : `${number(entry.amount)} ${entry.basis === "ML" ? "ml" : "g"}`) +
        (entry.estimated ? "Estimate" : "") +
        `${number(entry.kcal)} kcal` +
        `Protein ${number(entry.protein)} gCarbs ${number(entry.carbs)} gFat ${number(entry.fat)} gEdit`,
    ),
  );
  await expect(dailyStack(page)).toContainText(number(day.kcal.consumed));
  await expect(page.getByRole("region", { name: "Macronutrients" })).toContainText(number(day.protein.consumed));
  await expect(page.getByRole("region", { name: "Macronutrients" })).toContainText(number(day.carbs.consumed));
  return day;
}

/** The exact time and values in the database. */
const stored = (name: string) =>
  query(`SELECT to_char(eaten_at, 'YYYY-MM-DD HH24:MI:SS.US'), kcal, protein, carbs, fat FROM meal_entry
    WHERE name = '${name}'`)[0]!.split("|");

test("a new amount sends only the amount", async ({ page, api, apiRequests }) => {
  await api.setTargets(TARGETS);
  await api.log(...FULL_DAY);
  sql("UPDATE meal_entry SET eaten_at = eaten_at + interval '12.345678 seconds' WHERE name = 'Example Skyr'");
  const [time] = stored("Example Skyr");
  expect(time).toContain(":12.345678");
  await openToday(page);

  const dialog = await openEntry(page, "Example Skyr");
  await expect(dialog.getByLabel("Amount in g")).toHaveValue("250");
  await dialog.getByLabel("Amount in g").fill("312,5");
  await save(page);
  await expect(dialog).toBeHidden();
  await expect(page.getByText("The entry was changed.", { exact: true })).toBeVisible();

  const day = await expectScreenToMatch(page, api);
  expect(day.entries.find(({ name }) => name === "Example Skyr")).toMatchObject({ amount: 312.5, kcal: 197 });
  expect(changes(apiRequests).map((request) => request.postDataJSON())).toEqual([{ amount: 312.5 }]);
  expect(stored("Example Skyr")[0]).toBe(time);
});

test("a new time sends only the time and keeps the exact values", async ({ page, api, apiRequests }) => {
  await api.log({ ...BANANA, kcal: 105.37, protein: 1.26, carbs: 26.95, fat: 0.44 }, SKYR);
  await openToday(page);
  const values = stored("Banana").slice(1);
  expect(values).toEqual(["105.37", "1.26", "26.95", "0.44"]);

  const dialog = await openEntry(page, "Banana");
  await expect(dialog.getByLabel("Time")).toHaveValue("10:30");
  await dialog.getByLabel("Time").fill("06:05");
  await save(page);
  await expect(page.getByRole("listitem").first()).toContainText("6:05 AM");

  const { date } = await expectScreenToMatch(page, api);
  expect(changes(apiRequests).map((request) => request.postDataJSON())).toEqual([{ eatenAt: `${date}T06:05` }]);
  expect(stored("Banana").slice(1)).toEqual(values);
  // The entry is first now, and its button still has the focus.
  await expect(page.getByRole("button", { name: "Edit Banana" })).toBeFocused();
});

test("a time on another day removes the entry from today and names the day", async ({ page, api }) => {
  await api.log(BANANA, SKYR);
  const { date } = await api.today();
  const yesterday = addDays(date, -1);
  await openToday(page);
  const dialog = await openEntry(page, "Banana");
  await expect(dialog.getByLabel("Date")).toHaveValue(date);
  await dialog.getByLabel("Date").fill(yesterday);
  await dialog.getByLabel("Time").fill("23:59");
  await save(page);

  await expect(page.getByText(`The entry was changed. It is now on ${usDate(yesterday)}.`)).toBeVisible();
  await expect(page.getByRole("listitem")).toHaveCount(1);
  await expect(page.getByRole("heading", { name: "Today", exact: true })).toBeFocused();
  await expectScreenToMatch(page, api);
  expect((await api.day(yesterday)).entries).toMatchObject([{ name: "Banana", kcal: 105 }]);
});

test("all fields of an estimate", async ({ page, api, apiRequests }) => {
  await api.log(BANANA, SKYR);
  const { date } = await api.today();
  await openToday(page);
  const dialog = await openEntry(page, "Banana");
  await expect(dialog.getByLabel("Amount")).toHaveCount(0);
  await dialog.getByLabel("Description").fill(" Two bananas ");
  await dialog.getByLabel("Energy in kcal").fill("210,25");
  await dialog.getByLabel("Protein in g").fill("2.6");
  await dialog.getByLabel("Carbs in g").fill("54");
  await dialog.getByLabel("Fat in g").fill("0,85");
  await dialog.getByLabel("Time").fill("11:45");
  await save(page);
  await expect(page.getByText("Two bananas")).toBeVisible();

  await expectScreenToMatch(page, api);
  expect(changes(apiRequests).map((request) => request.postDataJSON())).toEqual([
    {
      estimate: { description: "Two bananas", kcal: 210.25, protein: 2.6, carbs: 54, fat: 0.85 },
      eatenAt: `${date}T11:45`,
    },
  ]);
  expect(stored("Two bananas").slice(1)).toEqual(["210.25", "2.60", "54.00", "0.85"]);
});

test("without a change nothing is sent", async ({ page, api, apiRequests }) => {
  await api.log(BANANA, SKYR);
  await openToday(page);
  for (const name of ["Banana", "Example Skyr"]) {
    const dialog = await openEntry(page, name);
    // The same number in another form is no change.
    await dialog.getByLabel(name === "Banana" ? "Energy" : "Amount").fill(name === "Banana" ? "105,0" : "250.00");
    await save(page);
    await expect(dialog).toBeHidden();
  }
  expect(changes(apiRequests)).toEqual([]);
});

test("deleting asks first", async ({ page, api, apiRequests }) => {
  await api.log(...FULL_DAY);
  await openToday(page);
  const dialog = await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill("300");
  // The second click must not hit the button that confirms.
  await dialog.getByRole("button", { name: "Delete entry" }).dblclick();
  await expect(dialog.getByText("Delete this entry? This cannot be undone.")).toBeVisible();
  await page.waitForTimeout(300);
  expect(changes(apiRequests)).toEqual([]);

  await dialog.getByRole("button", { name: "Keep entry" }).click();
  await expect(dialog.getByRole("button", { name: "Delete entry" })).toBeFocused();
  await expect(dialog.getByLabel("Amount")).toHaveValue("300");
  await dialog.getByRole("button", { name: "Cancel" }).click();
  await expect(dialog).toBeHidden();
  await expect(page.getByRole("button", { name: "Edit Example Skyr" })).toBeFocused();
  expect(changes(apiRequests)).toEqual([]);
  expect((await expectScreenToMatch(page, api)).entryCount).toBe(5);

  await openEntry(page, "Example Skyr");
  await dialog.getByRole("button", { name: "Delete entry" }).click();
  await dialog.getByRole("button", { name: "Yes, delete" }).click();
  await expect(page.getByText("The entry was deleted.")).toBeVisible();
  await expect(page.getByRole("listitem")).toHaveCount(4);
  await expect(page.getByRole("heading", { name: "Today", exact: true })).toBeFocused();
  expect((await expectScreenToMatch(page, api)).entryCount).toBe(4);
  expect(changes(apiRequests)).toHaveLength(1);
});

test("a double click or a repeated Enter sends one request", async ({ page, api, apiRequests }) => {
  await api.log(BANANA, SKYR);
  await openToday(page);
  await page.route("**/api/v1/entries/*", async (route) => {
    await new Promise((resolve) => setTimeout(resolve, 400));
    await route.continue();
  });
  const dialog = await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill("300");
  await dialog.getByRole("button", { name: "Save" }).dblclick();
  await expect(dialog).toBeHidden();
  expect(changes(apiRequests)).toHaveLength(1);

  await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill("310");
  for (let i = 0; i < 4; i++) {
    await page.keyboard.press("Enter");
  }
  await expect(dialog).toBeHidden();
  expect(changes(apiRequests)).toHaveLength(2);

  await openEntry(page, "Banana");
  const other = page.getByRole("dialog", { name: "Banana" });
  await other.getByRole("button", { name: "Delete entry" }).click();
  await other.getByRole("button", { name: "Yes, delete" }).dblclick();
  await expect(other).toBeHidden();
  expect(changes(apiRequests)).toHaveLength(3);
  await expect(page.getByRole("listitem")).toHaveCount(1);
  expect((await expectScreenToMatch(page, api)).entries[0]).toMatchObject({ amount: 310 });
});

test("the dialog stays open until there is an answer", async ({ page, api }) => {
  await api.log(SKYR);
  await openToday(page);
  let answer = () => {};
  const held = new Promise<void>((resolve) => (answer = resolve));
  await page.route("**/api/v1/entries/*", async (route) => {
    await held;
    await route.abort();
  });
  const dialog = await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill("300");
  await save(page);
  // Chromium lets a page prevent only the first one.
  for (let i = 0; i < 3; i++) {
    await page.keyboard.press("Escape");
  }
  await expect(dialog).toBeVisible();
  answer();
  await expect(dialog.getByText("Sammich cannot be reached.")).toBeVisible();
  await expect(dialog.getByLabel("Amount")).toHaveValue("300");
  await page.keyboard.press("Escape");
  await expect(dialog).toBeHidden();
  await expect(page.getByRole("button", { name: "Edit Example Skyr" })).toBeFocused();
});

test("no connection and an error 500 keep the input, which can be sent again", async ({ page, api, context }) => {
  await api.log(BANANA, SKYR);
  await openToday(page);
  const dialog = await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill("300");
  await context.setOffline(true);
  await save(page);
  await expect(dialog.getByRole("alert")).toContainText("Sammich cannot be reached.");
  await expect(dialog.getByLabel("Amount")).toHaveValue("300");
  await context.setOffline(false);

  await withServerError(async () => {
    await save(page);
    await expect(dialog.getByRole("alert")).toContainText("The server has a problem.");
  });
  await expect(dialog.getByLabel("Amount")).toHaveValue("300");
  await save(page);
  await expect(dialog).toBeHidden();
  await expect(page.getByText("300 g")).toBeVisible();
  await expectScreenToMatch(page, api);

  const other = await openEntry(page, "Banana");
  await other.getByRole("button", { name: "Delete entry" }).click();
  await withServerError(async () => {
    await other.getByRole("button", { name: "Yes, delete" }).click();
    await expect(other.getByRole("alert")).toContainText("The server has a problem.");
  });
  await other.getByRole("button", { name: "Yes, delete" }).click();
  await expect(page.getByRole("listitem")).toHaveCount(1);
  await expectScreenToMatch(page, api);
});

test("a change that was stored without an answer is found out", async ({ page, api }) => {
  await api.log(SKYR, BANANA);
  await openToday(page);
  // The request arrives, but its answer gets lost.
  const loseAnswer = async () =>
    page.route("**/api/v1/entries/*", async (route) => {
      await route.fetch();
      await route.abort();
    }, { times: 1 });

  await loseAnswer();
  const dialog = await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill("300");
  await save(page);
  await expect(dialog.getByText("Sammich cannot be reached.")).toBeVisible();
  // Back to the first value: it must be sent although it equals what the form showed at first.
  await dialog.getByLabel("Amount").fill("250");
  await save(page);
  await expect(dialog).toBeHidden();
  await expect(page.getByText("250 g")).toBeVisible();
  expect((await expectScreenToMatch(page, api)).entries[0]).toMatchObject({ amount: 250 });

  await loseAnswer();
  await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill("300");
  await save(page);
  await expect(dialog.getByText("Sammich cannot be reached.")).toBeVisible();
  await dialog.getByRole("button", { name: "Cancel" }).click();
  await expect(page.getByText("300 g")).toBeVisible();

  await loseAnswer();
  const other = await openEntry(page, "Banana");
  await other.getByRole("button", { name: "Delete entry" }).click();
  await other.getByRole("button", { name: "Yes, delete" }).click();
  await expect(other.getByText("Sammich cannot be reached.")).toBeVisible();
  await other.getByRole("button", { name: "Yes, delete" }).click();
  await expect(page.getByText("This entry no longer exists. It was already deleted.")).toBeVisible();
  await expect(page.getByRole("listitem")).toHaveCount(1);
  await expectScreenToMatch(page, api);
});

test("an ended session leads to the login with a single 401", async ({ page, api, apiRequests }) => {
  await api.log(SKYR);
  await openToday(page);
  const dialog = await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill("300");
  endSessions();
  apiRequests.length = 0;
  await save(page);
  await expect(page.getByText("Your session has ended. Log in again to continue.")).toBeVisible();
  await expect(page.getByLabel("Owner password")).toBeFocused();
  await expect(dialog).toHaveCount(0);
  await page.waitForTimeout(300);
  expect(apiRequests).toHaveLength(1);
});

test("refused values are explained next to their field", async ({ page, api, apiRequests }) => {
  await api.log(SKYR, BANANA);
  await openToday(page);
  const amount = await openEntry(page, "Example Skyr");
  const field = amount.getByLabel("Amount");
  for (const text of ["1.234", "1,234", "", "-5", "1e3"]) {
    await field.fill(text);
    await save(page);
    await expect(field).toHaveAccessibleDescription(text === "" ? "Enter a number." : /^Enter only digits/);
    await expect(field).toBeFocused();
    await expect(field).toHaveValue(text);
  }
  expect(changes(apiRequests)).toEqual([]);

  await field.fill("20000");
  await save(page);
  await expect(field).toHaveAccessibleDescription("Amount must be at most 10000 g or ml.");
  await expect(field).toBeFocused();
  await expect(field).toHaveValue("20000");
  await field.fill("250");
  await amount.getByLabel("Date").fill("1999-12-31");
  await save(page);
  await expect(amount.getByLabel("Date")).toHaveAccessibleDescription("The time must not be before 2000-01-01.");
  await expect(amount.getByLabel("Date")).toBeFocused();
  // The refused amount was not stored, so it is not a change any more.
  expect(Object.keys(changes(apiRequests).at(-1)!.postDataJSON())).toEqual(["eatenAt"]);
  await amount.getByRole("button", { name: "Cancel" }).click();

  const estimate = await openEntry(page, "Banana");
  await estimate.getByLabel("Description").fill("  ");
  await estimate.getByLabel("Fat").fill("1000,5");
  await save(page);
  await expect(estimate.getByLabel("Description")).toHaveAccessibleDescription("Description is required.");
  await expect(estimate.getByLabel("Fat")).toHaveAccessibleDescription("Fat must be between 0 and 1000.");
  await expect(estimate.getByLabel("Description")).toBeFocused();
  await expectScreenUnchanged(api);
});

async function expectScreenUnchanged(api: Api): Promise<void> {
  expect((await api.today()).entries).toMatchObject([{ amount: 250 }, { name: "Banana", kcal: 105, fat: 0.4 }]);
}

test("an entry that no longer exists", async ({ page, api }) => {
  await api.log(SKYR, BANANA);
  await openToday(page);
  const [skyr, banana] = (await api.today()).entries;
  const dialog = await openEntry(page, "Example Skyr");
  await api.deleteEntry(skyr!.id);
  await dialog.getByLabel("Amount").fill("300");
  await save(page);
  await expect(page.getByText("This entry no longer exists. It was already deleted.")).toBeVisible();
  await expect(dialog).toBeHidden();
  await expect(page.getByRole("listitem")).toHaveCount(1);
  await expect(page.getByRole("heading", { name: "Today", exact: true })).toBeFocused();

  const other = await openEntry(page, "Banana");
  await api.deleteEntry(banana!.id);
  await other.getByRole("button", { name: "Delete entry" }).click();
  await other.getByRole("button", { name: "Yes, delete" }).click();
  await expect(page.getByText("This entry no longer exists.")).toBeVisible();
  await expect(page.getByText("Nothing is logged for today yet.")).toBeVisible();
});

test("a failed refresh after a change says that the data is old", async ({ page, api }) => {
  await api.log(...FULL_DAY);
  await openToday(page);
  await withoutRefresh(page, async () => {
    const dialog = await openEntry(page, "Slice of birthday cake at the office");
    await dialog.getByLabel("Energy").fill("500");
    await save(page);
    await expect(dialog).toBeHidden();
    const alert = page.getByRole("alert").filter({ hasText: "Your change was saved, but you see old data from" });
    await expect(alert).toBeInViewport();
    await expect(page.getByText("The entry was changed.")).toBeVisible();
    await expect(page.getByText("Old data", { exact: true })).toBeVisible();
    await expect(page.getByText("410 kcal")).toBeVisible();
  });
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(page.getByText("500 kcal")).toBeVisible();
  await expect(page.getByText("Old data", { exact: true })).toBeHidden();
  await expectScreenToMatch(page, api);
});

test("nothing in the background closes the dialog or changes what was typed", async ({ page, api, apiRequests }) => {
  await api.log(SKYR);
  await page.clock.install();
  await openToday(page);
  const dialog = await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill("300");
  const expectInput = async () => {
    await expect(dialog).toBeVisible();
    await expect(dialog.getByLabel("Amount")).toHaveValue("300");
    await expect(dialog.getByLabel("Amount")).toBeFocused();
  };

  // Another client changes the entry, and returning to the tab loads it.
  sql("UPDATE meal_entry SET amount = 260, kcal = 164");
  await page.clock.fastForward("00:31");
  await returnToTab(page);
  await expect(page.locator("li")).toContainText("260 g");
  await expectInput();

  // The day disappears at midnight, and with it the entry behind the dialog.
  apiRequests.length = 0;
  await page.route("**/api/v1/summary/today", (route) => route.abort());
  await page.clock.fastForward("24:00:00");
  await expect(page.locator("li")).toHaveCount(0);
  await expect.poll(() => apiRequests.length).toBe(1);
  await expectInput();
  await page.unroute("**/api/v1/summary/today");

  await dialog.getByRole("button", { name: "Save" }).click();
  await expect(dialog).toBeHidden();
  await expect(page.getByRole("listitem")).toContainText("300 g");
  await expect(page.getByRole("heading", { name: "Today", exact: true })).toBeFocused();
  await expectScreenToMatch(page, api);
});

test.describe("on a device in New York", () => {
  test.use({ timezoneId: "America/New_York" });

  test("times are those of the server", async ({ page, api, apiRequests }) => {
    await api.log(SKYR);
    const { date } = await api.today();
    await openToday(page);
    const dialog = await openEntry(page, "Example Skyr");
    await expect(dialog.getByLabel("Date")).toHaveValue(date);
    await expect(dialog.getByLabel("Time")).toHaveValue("07:15");
    await expect(dialog.getByLabel("Time")).toHaveAccessibleDescription("In the timezone Europe/Berlin");
    await dialog.getByLabel("Time").fill("00:30");
    await save(page);
    await expect(page.getByRole("listitem")).toContainText("12:30 AM");
    expect(changes(apiRequests)[0]!.postDataJSON()).toEqual({ eatenAt: `${date}T00:30` });
    const [entry] = (await expectScreenToMatch(page, api)).entries;
    const inBerlin = new Intl.DateTimeFormat("sv-SE", {
      timeZone: "Europe/Berlin",
      dateStyle: "short",
      timeStyle: "short",
    }).format(new Date(entry!.eatenAt));
    expect(inBerlin).toBe(`${date} 00:30`);
    await openEntry(page, "Example Skyr");
    await checkAccessibility(page);
  });
});

test("in German, values have a comma and can be saved as they are shown", async ({ browser, baseURL, address, api }) => {
  await api.log({ ...BANANA, kcal: 1050, protein: 1.5 });
  const context = await browser.newContext({
    baseURL,
    ignoreHTTPSErrors: true,
    locale: "de-DE",
    extraHTTPHeaders: { "x-test-address": address },
  });
  const page = await context.newPage();
  await openToday(page);
  const dialog = await openEntry(page, "Banana");
  await expect(dialog.getByLabel("Energy")).toHaveValue("1050");
  await expect(dialog.getByLabel("Protein")).toHaveValue("1,5");
  await dialog.getByLabel("Fat").fill("0,7");
  await save(page);
  await expect(page.getByText("Fat 0,7 g").first()).toBeVisible();
  expect((await api.today()).entries).toMatchObject([{ kcal: 1050, protein: 1.5, fat: 0.7 }]);
  await context.close();
});

test("a first value is sent again if the refresh after a change failed", async ({ page, api, apiRequests }) => {
  await api.log(SKYR, BANANA);
  await openToday(page);
  await withoutRefresh(page, async () => {
    const dialog = await openEntry(page, "Example Skyr");
    await dialog.getByLabel("Amount").fill("300");
    await save(page);
    await expect(page.getByText("Your change was saved, but you see old data from")).toBeVisible();
    expect((await api.today()).entries[0]).toMatchObject({ amount: 300 });

    await openEntry(page, "Example Skyr");
    await expect(dialog.getByLabel("Amount")).toHaveValue("250");
    await dialog.getByLabel("Amount").fill("250");
    await dialog.getByRole("button", { name: "Save" }).dblclick();
    await expect(dialog).toBeHidden();
    await expect(page.getByText("The entry was changed.")).toBeVisible();
    expect((await api.today()).entries[0]).toMatchObject({ amount: 250 });

    // The same for an estimate. What was not edited is not sent.
    const other = await openEntry(page, "Banana");
    await other.getByLabel("Energy").fill("105");
    await save(page);
    await expect(other).toBeHidden();
    await openEntry(page, "Banana");
    await save(page);
    await expect(other).toBeHidden();
  });
  expect(changes(apiRequests).map((request) => request.postDataJSON())).toEqual([
    { amount: 300 },
    { amount: 250 },
    { estimate: { description: "Banana", kcal: 105, protein: 1.3, carbs: 27, fat: 0.4 } },
  ]);
  await expect(page.getByText("Old data", { exact: true })).toBeVisible();
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(page.getByText("Old data", { exact: true })).toBeHidden();
  await expectScreenToMatch(page, api);
});

test("a dialog with an old value compares with the new data behind it", async ({ page, api }) => {
  await api.log(SKYR);
  await page.clock.install();
  await openToday(page);
  const dialog = await openEntry(page, "Example Skyr");
  await withoutRefresh(page, async () => {
    await dialog.getByLabel("Amount").fill("300");
    await save(page);
    await expect(page.getByText("Your change was saved, but you see old data from")).toBeVisible();
    await openEntry(page, "Example Skyr");
  });
  await page.clock.fastForward("00:31");
  await returnToTab(page);
  await expect(page.locator("li")).toContainText("300 g");
  await expect(dialog.getByLabel("Amount")).toHaveValue("250");
  await dialog.getByLabel("Amount").fill("250");
  await save(page);
  await expect(dialog).toBeHidden();
  await expect(page.getByText("250 g")).toBeVisible();
  expect((await expectScreenToMatch(page, api)).entries[0]).toMatchObject({ amount: 250 });
});

test("after a deletion without an answer, closing the dialog loads the day", async ({ page, api, apiRequests }) => {
  await api.log(SKYR, BANANA);
  await openToday(page);
  await loseAnswer(page);
  const dialog = await openEntry(page, "Banana");
  await dialog.getByRole("button", { name: "Delete entry" }).click();
  await dialog.getByRole("button", { name: "Yes, delete" }).click();
  await expect(dialog.getByText("Sammich cannot be reached.")).toBeVisible();
  await dialog.getByRole("button", { name: "Keep entry" }).click();
  await dialog.getByRole("button", { name: "Cancel" }).click();
  await expect(page.getByRole("listitem")).toHaveCount(1);
  expect((await expectScreenToMatch(page, api)).entryCount).toBe(1);

  // If the session has ended in the meantime, this refresh is the only request that finds out.
  await loseAnswer(page);
  const other = await openEntry(page, "Example Skyr");
  await other.getByLabel("Amount").fill("300");
  await save(page);
  await expect(other.getByText("Sammich cannot be reached.")).toBeVisible();
  endSessions();
  apiRequests.length = 0;
  await other.getByRole("button", { name: "Cancel" }).click();
  await expect(page.getByText("Your session has ended. Log in again to continue.")).toBeVisible();
  await page.waitForTimeout(300);
  expect(apiRequests).toHaveLength(1);
});
