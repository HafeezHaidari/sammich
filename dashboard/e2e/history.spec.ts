import type { Page, Request } from "@playwright/test";
import type { DaySummary, Progress } from "../src/lib/api";
import {
  addDays,
  type Api,
  blockAddress,
  dailyStack,
  endSessions,
  expect,
  FULL_DAY,
  logWeek,
  loseAnswer,
  mondayOf,
  openEntry,
  openHistory,
  openToday,
  reconnectInVain,
  returnToTab,
  setPastTargets,
  submitPassword,
  TARGETS,
  test,
  usDate,
  withoutRefresh,
  withServerError,
} from "./fixtures";
import { ownerPassword } from "./stack";

const SKYR = FULL_DAY[0]!;
const BANANA = FULL_DAY[2]!;
/** A Wednesday in the past. */
const DAY = "2026-03-11";

const items = (page: Page) => page.getByRole("listitem");
const heading = (page: Page) => page.getByRole("heading", { level: 1 });
const link = (page: Page, name: string) => page.getByRole("main").getByRole("link", { name, exact: true });
const save = (page: Page) => page.getByRole("dialog").getByRole("button", { name: "Save" }).click();
const changes = (requests: Request[]) => requests.filter((request) => ["PATCH", "DELETE"].includes(request.method()));
const paths = (requests: Request[]) =>
  requests.map((request) => new URL(request.url())).map(({ pathname, search }) => pathname.replace("/api/v1", "") + search);
const weekday = (date: string) => new Date(`${date}T00:00:00Z`).toLocaleDateString("en", { timeZone: "UTC", weekday: "long" });
const number = (value: number) => new Intl.NumberFormat("en-US").format(value);

/** What the list says about a day of the API. */
function textOf(day: DaySummary, today: string): string {
  const title = `${weekday(day.date)} ${usDate(day.date)}${day.date === today ? "Today" : ""}`;
  if (day.entryCount === 0) {
    return `${title}Nothing is logged.`;
  }
  const { consumed, target, remaining }: Progress = day.kcal;
  const energy =
    target === null
      ? `${number(consumed)} kcal eaten`
      : `${number(Math.abs(remaining!))} kcal ${remaining! < 0 ? "over" : "left"}${number(consumed)} of ${number(target)} kcal eaten`;
  const protein = number(day.protein.consumed) + (day.protein.target === null ? "" : ` of ${number(day.protein.target)}`);
  const estimates = day.estimatedCount === 0 ? "" : `${day.estimatedCount} estimate${day.estimatedCount === 1 ? "" : "s"}`;
  return `${title}Energy${energy}Protein ${protein} g${estimates}`;
}

async function expectWeekToMatch(page: Page, api: Api, from: string, to: string): Promise<DaySummary[]> {
  const { date: today } = await api.today();
  const days = (await api.days(from, to)).reverse();
  await expect(items(page)).toHaveText(days.map((day) => textOf(day, today)));
  for (const [index, day] of days.entries()) {
    const bar = items(page).nth(index).getByRole("progressbar");
    if (day.entryCount === 0 || day.kcal.target === null) {
      await expect(bar).toHaveCount(0);
    } else {
      await expect(bar).toHaveAttribute("aria-valuetext", `${day.kcal.percent}%`);
    }
  }
  return days;
}

/** Everything a day shows, without the time of the data. */
async function contentOf(page: Page): Promise<string[]> {
  return [
    await dailyStack(page).innerText(),
    ...(await items(page).allInnerTexts()),
    ...(await page.getByRole("progressbar").evaluateAll((bars) => bars.map((bar) => bar.getAttribute("aria-valuetext")!))),
  ];
}

test("a week with every kind of day has the values of the API", async ({ page, api, apiRequests }) => {
  const monday = await logWeek(api);
  const sunday = addDays(monday, 6);
  await openHistory(page, `?week=${monday}`);
  const days = await expectWeekToMatch(page, api, monday, sunday);
  // So that the comparison above cannot pass by accident.
  expect(days.map((day) => [day.kcal.target, day.protein.target, day.entryCount, day.estimatedCount]).reverse()).toEqual([
    [1000, 40, 5, 2],
    [1000, 40, 2, 2],
    [1000, 40, 0, 0],
    [2200, 150, 1, 1],
    [null, 150.5, 2, 2],
    [null, null, 1, 1],
    [100_000, 12_345.5, 2, 2],
  ]);
  const over = items(page).last();
  await expect(over).toContainText("111 kcal over");
  await expect(over.locator("p", { hasText: "kcal over" }).locator("svg")).toHaveCount(1);
  expect(paths(apiRequests).slice(-2)).toEqual(["/summary/today", `/days?from=${monday}&to=${sunday}`]);
  await expect(page).toHaveTitle("History – Sammich");
});

test("the current week ends with today, which leads to the today screen", async ({ page, api }) => {
  const { date: today } = await api.today();
  const monday = mondayOf(today);
  await api.setTargets(TARGETS);
  await api.log({ ...BANANA, time: "00:00" });
  // An entry can be up to 24 hours ahead. The week does not show that day, but its page does.
  await api.logOn(addDays(today, 1), { ...SKYR, time: "00:00" });
  await openHistory(page);
  await expectWeekToMatch(page, api, monday, today);
  await expect(page.getByText(`This week: ${usDate(monday)} – ${usDate(addDays(monday, 6))}`)).toBeVisible();
  await expect(link(page, "Next week")).toHaveCount(0);
  await expect(link(page, "Previous week")).toHaveAttribute("href", `/history?week=${addDays(monday, -7)}`);
  await items(page).first().getByRole("link").click();
  await expect(page).toHaveURL(/\/$/);
  await expect(page.getByText("Today's meals")).toBeVisible();

  await page.goto(`/history?date=${addDays(today, 1)}`);
  await expect(items(page)).toHaveCount(1);
  await expect(items(page)).toContainText("Example Skyr");
  await expect(link(page, "Next day")).toHaveCount(0);
  await expect(link(page, "Previous day")).toHaveAttribute("href", "/");
  await expect(link(page, "Week")).toHaveAttribute("href", `/history?week=${monday}`);

  await page.goto(`/history?date=${addDays(today, 20)}`);
  await expect(page.getByText("Nothing is logged for this day.")).toBeVisible();
  await expect(link(page, "Previous day")).toHaveCount(0);
  await expect(link(page, "Next day")).toHaveCount(0);
  await expect(link(page, "Week")).toHaveAttribute("href", `/history?week=${monday}`);
});

test("a week that has not started says so and loads no days", async ({ page, api, apiRequests }) => {
  const next = addDays(mondayOf((await api.today()).date), 7);
  await openHistory(page, `?week=${next}`);
  await expect(page.getByText("This week has not started yet.")).toBeVisible();
  await expect(items(page)).toHaveCount(0);
  await expect(page.getByRole("navigation", { name: "Weeks" })).toHaveCount(0);
  expect(paths(apiRequests).at(-1)).toBe("/summary/today");
  await link(page, "Go to the current week").click();
  await expect(items(page).first()).toContainText("Today");
});

for (const timezoneId of ["Europe/Berlin", "Pacific/Auckland", "America/Los_Angeles"]) {
  test.describe(`on a device in ${timezoneId}`, () => {
    test.use({ timezoneId });

    test("weeks start on Monday and have the days of the server", async ({ page, api, apiRequests }) => {
      const { date: today } = await api.today();
      await openHistory(page);
      await expect(items(page).first()).toContainText(`${weekday(today)} ${usDate(today)}Today`);
      await expect(items(page).last()).toContainText(`Monday ${usDate(mondayOf(today))}`);

      for (const [day, monday, sunday] of [
        ["2025-01-01", "2024-12-30", "2025-01-05"],
        ["2021-01-03", "2020-12-28", "2021-01-03"],
        ["2024-02-29", "2024-02-26", "2024-03-03"],
        // Both clock changes of 2026 in Berlin.
        ["2026-03-29", "2026-03-23", "2026-03-29"],
        ["2026-10-25", "2026-10-19", "2026-10-25"],
      ] as const) {
        // The first and the last minute of the day.
        await api.logOn(day, { ...BANANA, time: "00:00" }, { ...BANANA, kcal: 200, time: "23:59" });
        await page.goto(`/history?week=${day}`);
        const days = await expectWeekToMatch(page, api, monday, sunday);
        expect(days).toHaveLength(7);
        expect(days.filter(({ entryCount }) => entryCount > 0)).toMatchObject([{ date: day, kcal: { consumed: 305 } }]);
        await expect(items(page).last()).toContainText("Monday");
        await expect(page.getByText(`${usDate(monday)} – ${usDate(sunday)}`)).toBeVisible();
        expect(paths(apiRequests).at(-1)).toBe(`/days?from=${monday}&to=${sunday}`);
        await expect(link(page, "Previous week")).toHaveAttribute("href", `/history?week=${addDays(monday, -7)}`);
        await expect(link(page, "Next week")).toHaveAttribute("href", `/history?week=${addDays(monday, 7)}`);

        await items(page).filter({ hasText: usDate(day) }).getByRole("link").click();
        await expect(heading(page)).toHaveText(usDate(day));
        await expect(page.getByText(weekday(day), { exact: true })).toBeVisible();
        await expect(items(page)).toHaveCount(2);
        await expect(items(page).first()).toContainText("12:00 AM");
        await expect(items(page).last()).toContainText("11:59 PM");
        await expect(link(page, "Previous day")).toHaveAttribute("href", `/history?date=${addDays(day, -1)}`);
        await expect(link(page, "Next day")).toHaveAttribute("href", `/history?date=${addDays(day, 1)}`);
        await expect(link(page, "Week")).toHaveAttribute("href", `/history?week=${monday}`);
      }
    });
  });
}

test("the first week of the API sends and links no day before it", async ({ page, api, apiRequests }) => {
  void api;
  await openHistory(page, "?week=2000-01-01");
  await expect(items(page)).toHaveCount(2);
  expect(paths(apiRequests).at(-1)).toBe("/days?from=2000-01-01&to=2000-01-02");
  await expect(link(page, "Previous week")).toHaveCount(0);
  await items(page).last().getByRole("link").click();
  await expect(heading(page)).toHaveText("01/01/2000");
  await expect(link(page, "Previous day")).toHaveCount(0);
  await link(page, "Week").click();
  await expect(items(page)).toHaveCount(2);
  await link(page, "Next week").click();
  await expect(items(page)).toHaveCount(7);
  await link(page, "Previous week").click();
  await expect(items(page)).toHaveCount(2);
});

test("after midnight, an open page does not call yesterday today and keeps its data", async ({ page, api, context }) => {
  const { date: today } = await api.today();
  const yesterday = addDays(today, -1);
  await api.logOn(yesterday, SKYR);
  await page.clock.install();
  await openHistory(page);
  const first = items(page).first();
  await expect(first).toContainText("Today");
  await context.setOffline(true);
  await page.clock.fastForward("24:00:00");
  await expect(page.getByRole("alert").filter({ hasText: "Sammich cannot be reached." })).toContainText("You see old data from");
  await expect(first).toContainText(usDate(today));
  await expect(first).not.toContainText("Today");
  await expect(first.getByRole("link")).toHaveAttribute("href", `/history?date=${today}`);

  await context.setOffline(false);
  await page.goto(`/history?date=${yesterday}`);
  const dialog = await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill("300");
  await context.setOffline(true);
  await page.clock.fastForward("24:00:00");
  // A dialog hides everything behind it from the roles.
  await expect(page.getByText("Sammich cannot be reached.")).toBeVisible();
  await expect(dialog.getByLabel("Amount")).toHaveValue("300");
  await dialog.getByRole("button", { name: "Cancel" }).click();
  await expect(heading(page)).toHaveText(usDate(yesterday));
  await expect(items(page)).toContainText("250 g");
  // The day that was today is an earlier one now.
  await expect(link(page, "Next day")).toHaveAttribute("href", `/history?date=${today}`);
});

test("a day shows the same as the today screen", async ({ page, api }) => {
  const { date } = await api.today();
  await api.setTargets({ ...TARGETS, carbs: undefined, fat: 30.5 });
  await api.log(...FULL_DAY);
  await openToday(page);
  const expected = await contentOf(page);
  expect(expected).toHaveLength(1 + 5 + 3);
  await page.goto(`/history?date=${date}`);
  await expect(items(page)).toHaveCount(5);
  expect(await contentOf(page)).toEqual(expected);
  await expect(heading(page)).toHaveText(usDate(date));
  // Only the today screen says "today".
  await expect(page.getByRole("main")).not.toContainText(/today/i);
});

test("each day has the targets of its time, also without any", async ({ page, api }) => {
  setPastTargets("2026-03-11", { kcal: 2000 });
  await api.logOn("2026-03-10", BANANA);
  await api.logOn("2026-03-11", SKYR);
  await openHistory(page, "?date=2026-03-10");
  await expect(page.getByText("There are no targets for this day.")).toBeVisible();
  await expect(page.getByRole("progressbar")).toHaveCount(0);
  await expect(link(page, "Set targets")).toHaveCount(0);
  await link(page, "Next day").click();
  await expect(dailyStack(page)).toContainText("1,842 kcal left");
  await expect(page.getByText("There are no targets for this day.")).toHaveCount(0);
});

test("changing an amount and an estimate, moving and deleting", async ({ page, api, apiRequests }) => {
  setPastTargets("2026-03-01", TARGETS);
  await api.logOn(DAY, SKYR, BANANA);
  await openHistory(page, `?date=${DAY}`);
  let dialog = await openEntry(page, "Example Skyr");
  await expect(dialog.getByLabel("Date")).toHaveValue(DAY);
  await dialog.getByLabel("Amount").fill("300");
  await save(page);
  await expect(page.getByText("The entry was changed.", { exact: true })).toBeVisible();
  await expect(items(page).first()).toContainText("300 g");
  await expect(dailyStack(page)).toContainText("294 of 2,200 kcal eaten");
  await expect(page.getByRole("button", { name: "Edit Example Skyr" })).toBeFocused();

  dialog = await openEntry(page, "Banana");
  await dialog.getByLabel("Energy").fill("110");
  await save(page);
  await expect(items(page).last()).toContainText("110 kcal");
  expect(changes(apiRequests).map((request) => request.postDataJSON())).toEqual([
    { amount: 300 },
    { estimate: { description: "Banana", kcal: 110, protein: 1.3, carbs: 27, fat: 0.4 } },
  ]);

  dialog = await openEntry(page, "Banana");
  await dialog.getByLabel("Date").fill(addDays(DAY, -1));
  await save(page);
  await expect(page.getByText("The entry was changed. It is now on 03/10/2026.")).toBeVisible();
  await expect(items(page)).toHaveCount(1);
  await expect(heading(page)).toBeFocused();
  expect((await api.day("2026-03-10")).entries).toMatchObject([{ name: "Banana", kcal: 110 }]);

  dialog = await openEntry(page, "Example Skyr");
  await dialog.getByRole("button", { name: "Delete entry" }).click();
  await dialog.getByRole("button", { name: "Yes, delete" }).click();
  await expect(page.getByText("The entry was deleted.")).toBeVisible();
  await expect(page.getByText("Nothing is logged for this day.")).toBeVisible();
  await expect(heading(page)).toBeFocused();
  expect((await api.day(DAY)).entryCount).toBe(0);

  // The week has the new values.
  await link(page, "Week").click();
  await expectWeekToMatch(page, api, "2026-03-09", "2026-03-15");
});

test("changes without a clear answer, and an entry that no longer exists", async ({ page, api }) => {
  await api.logOn(DAY, SKYR, BANANA);
  await openHistory(page, `?date=${DAY}`);
  await loseAnswer(page);
  const dialog = await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill("300");
  await save(page);
  await expect(dialog.getByText("Sammich cannot be reached.")).toBeVisible();
  await dialog.getByRole("button", { name: "Cancel" }).click();
  await expect(items(page).first()).toContainText("300 g");

  await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill("310");
  await withServerError(async () => {
    await save(page);
    await expect(dialog.getByRole("alert")).toContainText("The server has a problem.");
  });
  await expect(dialog.getByLabel("Amount")).toHaveValue("310");
  await save(page);
  await expect(items(page).first()).toContainText("310 g");

  const other = await openEntry(page, "Banana");
  await api.deleteEntry((await api.day(DAY)).entries[1]!.id);
  await other.getByRole("button", { name: "Delete entry" }).click();
  await other.getByRole("button", { name: "Yes, delete" }).click();
  await expect(page.getByText("This entry no longer exists. It was already deleted.")).toBeVisible();
  await expect(items(page)).toHaveCount(1);

  await withoutRefresh(page, async () => {
    await openEntry(page, "Example Skyr");
    await dialog.getByLabel("Amount").fill("250");
    await save(page);
    await expect(page.getByText("Your change was saved, but you see old data from")).toBeVisible();
    await expect(items(page)).toContainText("310 g");
  });
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(items(page)).toContainText("250 g");
});

test("an ended session leads to the login with a single 401 and back to the same day", async ({ page, api, apiRequests }) => {
  await api.logOn(DAY, SKYR);
  await openHistory(page, `?date=${DAY}`);
  const dialog = await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill("300");
  endSessions();
  apiRequests.length = 0;
  await save(page);
  await expect(page.getByText("Your session has ended. Log in again to continue.")).toBeVisible();
  await page.waitForTimeout(300);
  expect(apiRequests).toHaveLength(1);
  await submitPassword(page, ownerPassword());
  await expect(heading(page)).toHaveText(usDate(DAY));
  await expect(heading(page)).toBeFocused();
  await expect(items(page)).toContainText("250 g");

  await link(page, "Week").click();
  await expect(items(page)).toHaveCount(7);
  endSessions();
  apiRequests.length = 0;
  await page.getByRole("button", { name: "Refresh" }).click();
  await expect(page.getByText("Your session has ended. Log in again to continue.")).toBeVisible();
  await page.waitForTimeout(300);
  expect(apiRequests).toHaveLength(1);
  await submitPassword(page, ownerPassword());
  await expect(items(page)).toHaveCount(7);
  await expect(page).toHaveURL(/\/history\?week=2026-03-09$/);
});

test("reloading and going back lead to the same week and day", async ({ page, api }) => {
  await api.logOn(DAY, SKYR);
  await openHistory(page, `?week=${DAY}`);
  await page.reload();
  await expect(items(page)).toHaveCount(7);
  await items(page).filter({ hasText: usDate(DAY) }).getByRole("link").click();
  await expect(items(page)).toContainText("Example Skyr");
  await page.reload();
  await expect(items(page)).toContainText("Example Skyr");
  await link(page, "Previous day").click();
  await expect(heading(page)).toHaveText("03/10/2026");
  await page.goBack();
  await expect(heading(page)).toHaveText(usDate(DAY));
  await expect(items(page)).toContainText("Example Skyr");
  await page.goBack();
  await expect(items(page)).toHaveCount(7);
  await expect(page.getByText("03/09/2026 – 03/15/2026")).toBeVisible();
  await page.goForward();
  await expect(heading(page)).toHaveText(usDate(DAY));
});

test("an address that is not valid sends nothing", async ({ page, api, apiRequests }) => {
  void api;
  for (const query of [
    ...["date=", "week=", "date", "date=2026-02-30", "week=2026-13-01", "date=1999-12-31", "week=1999-12-27"],
    ...["date=2100-01-01", "date=2026-3-11", "date=2026-03-11T00:00", "other=2026-03-11", "date=2026-03-11&other=1"],
    ...["date=2026-03-11&date=2026-03-11", "week=2026-03-09&week=2026-03-09", "week=2026-03-09&date=2026-03-11"],
    ...["date=../tokens/0b8f7c52-6f0e-4c43-9d55-0f6b5a0c9e11", "date=..%2Ftokens%2F0b8f7c52", "week=2026-03-09%26to=2026-12-31"],
  ]) {
    await page.goto(`/history?${query}`);
    await expect(page.getByText("This address is not valid."), query).toBeVisible();
    await expect(link(page, "Go to the current week")).toHaveAttribute("href", "/history");
  }
  await page.waitForTimeout(300);
  expect(apiRequests).toEqual([]);
  await link(page, "Go to the current week").click();
  await submitPassword(page, ownerPassword());
  await expect(items(page).first()).toContainText("Today");
});

test("a slow answer never appears under the heading of another week or day", async ({ page, api }) => {
  await api.logOn(DAY, SKYR);
  await api.logOn("2026-03-10", BANANA);
  await openHistory(page, `?week=${DAY}`);
  let release = () => {};
  const held = new Promise<void>((resolve) => (release = resolve));
  // Real answers, but only after the page shows something else.
  await page.route(/\/days(\?from=2026-03-09|\/2026-03-11)/, async (route) => {
    const response = await route.fetch();
    await held;
    await route.fulfill({ response }).catch(() => {});
  });
  await page.getByRole("button", { name: "Refresh" }).click();
  await expect(page.getByText("Refreshing …")).toBeVisible();
  await link(page, "Previous week").click();
  await expect(page.getByText("03/02/2026 – 03/08/2026")).toBeVisible();
  await expect(items(page)).toHaveCount(7);

  await page.goto(`/history?date=${DAY}`);
  await expect(page.getByText("Loading …")).toBeVisible();
  await page.goto("/history?date=2026-03-10");
  await expect(items(page)).toContainText("Banana");
  release();
  await page.waitForTimeout(300);
  await expect(heading(page)).toHaveText("03/10/2026");
  await expect(items(page)).toHaveCount(1);
  await expect(items(page)).toContainText("Banana");
});

for (const [name, query] of [["week", `?week=${DAY}`], ["day", `?date=${DAY}`]] as const) {
  test(`errors and old data of a ${name}`, async ({ page, api, context }) => {
    await api.logOn(DAY, SKYR);
    await withServerError(async () => {
      await page.goto(`/history${query}`);
      await submitPassword(page, ownerPassword());
      await expect(page.getByRole("alert").filter({ hasText: "The server has a problem." })).toBeVisible();
      await expect(items(page)).toHaveCount(0);
    });
    await page.getByRole("button", { name: "Try again" }).click();
    await expect(page.getByText("158 kcal").first()).toBeVisible();
    await expect(heading(page)).toBeFocused();

    const time = await page.locator("footer time").textContent();
    await context.setOffline(true);
    await page.getByRole("button", { name: "Refresh" }).click();
    const alert = page.getByRole("alert").filter({ hasText: "Sammich cannot be reached." });
    await expect(alert).toContainText(`You see old data from ${time}.`);
    await expect(page.getByText("Old data", { exact: true })).toBeVisible();
    await expect(page.getByText("158 kcal").first()).toBeVisible();
    await reconnectInVain(page);
    await page.getByRole("button", { name: "Try again" }).click();
    await expect(alert).toBeHidden();
    await expect(page.getByText("Old data", { exact: true })).toBeHidden();

    await blockAddress(page);
    endSessions();
    await page.reload();
    await expect(page.getByRole("alert").filter({ hasText: "Too many failed attempts" })).toContainText("Try again in");
  });
}

test("returning to the tab updates at most every 30 seconds", async ({ page, api, apiRequests }) => {
  await page.clock.install();
  await openHistory(page, `?week=${DAY}`);
  await api.logOn(DAY, SKYR);
  apiRequests.length = 0;
  await returnToTab(page);
  await page.waitForTimeout(300);
  expect(apiRequests).toHaveLength(0);
  await page.clock.fastForward("00:31");
  await returnToTab(page);
  await returnToTab(page);
  await expect(page.getByText("158 kcal")).toBeVisible();
  expect(paths(apiRequests)).toEqual(["/summary/today", "/days?from=2026-03-09&to=2026-03-15"]);
});

test("a week and a day work with the keyboard, and the whole card leads to the day", async ({ page, api }) => {
  await api.logOn(DAY, SKYR);
  await openHistory(page, `?week=${DAY}`);
  const day = items(page).filter({ hasText: usDate(DAY) }).getByRole("link");
  await day.focus();
  await page.keyboard.press("Enter");
  await expect(heading(page)).toHaveText(usDate(DAY));
  await link(page, "Week").focus();
  await page.keyboard.press("Enter");
  await expect(day).toBeVisible();
  const card = items(page).filter({ hasText: usDate(DAY) });
  const { width, height } = (await card.boundingBox())!;
  await card.click({ position: { x: width - 30, y: height - 15 } });
  await expect(heading(page)).toHaveText(usDate(DAY));
});

test.describe("in de-DE", () => {
  test.use({ locale: "de-DE" });

  test("the week still starts on Monday, and numbers and dates are German", async ({ page, api }) => {
    setPastTargets("2026-03-01", TARGETS);
    await api.logOn(DAY, SKYR);
    await openHistory(page, `?week=${DAY}`);
    await expect(items(page).last()).toContainText("Monday 09.03.2026");
    await expect(items(page).filter({ hasText: "11.03.2026" })).toContainText("158 of 2.200 kcal eatenProtein 27,5 of 150 g");
  });
});
