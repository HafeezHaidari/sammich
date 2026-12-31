import type { Page } from "@playwright/test";
import type { Day } from "../src/lib/api";
import { dailyStack, expect, FULL_DAY, openToday, reconnectInVain, returnToTab, submitPassword, TARGETS, test, withServerError } from "./fixtures";
import { ownerPassword } from "./stack";

const main = (page: Page) => page.getByRole("main");
const macro = (page: Page, name: string) =>
  page.getByRole("region", { name: "Macronutrients" }).locator("div").filter({ has: page.getByRole("heading", { name }) });

test("day without entries and targets", async ({ page, api }) => {
  expect(await api.today()).toMatchObject({ targetsSet: false, entryCount: 0 });
  await openToday(page);
  await expect(page.getByText("No targets are set.")).toBeVisible();
  await expect(page.getByText("Nothing is logged for today yet.")).toBeVisible();
  await expect(dailyStack(page).getByText("0 kcal eaten", { exact: true })).toBeVisible();
  await expect(macro(page, "Protein")).toContainText("0 g eaten");
  await expect(page.getByRole("progressbar")).toHaveCount(0);
});

test("full day with estimates, in the order of the screen", async ({ page, api }) => {
  await api.setTargets(TARGETS);
  await api.log(...FULL_DAY);
  await openToday(page);

  await expect(dailyStack(page)).toContainText("1,089 kcal left");
  await expect(page.getByRole("progressbar")).toHaveCount(4);
  const items = page.getByRole("listitem");
  await expect(items).toHaveCount(5);
  await expect(items.nth(0)).toContainText("Example Skyr");
  await expect(items.nth(0)).toContainText("250 g");
  await expect(items.nth(1)).toContainText("187.5 ml");
  await expect(items.filter({ hasText: "Estimate" })).toHaveCount(2);
  await expect(items.filter({ hasText: "Banana" })).toContainText("Estimate");

  const tops = await Promise.all(
    [dailyStack(page), macro(page, "Protein"), page.getByText("As of")].map(
      async (part) => (await part.boundingBox())!.y,
    ),
  );
  expect(tops).toEqual([...tops].sort((a, b) => a - b));
  // What remains is the largest number.
  const largest = await main(page).evaluate((element) => {
    const all = [...element.querySelectorAll("*")].filter((child) => child.childElementCount === 0 && /\d/.test(child.textContent));
    const size = (child: Element) => Number.parseFloat(getComputedStyle(child).fontSize);
    return all.reduce((a, b) => (size(b) > size(a) ? b : a)).textContent;
  });
  expect(largest).toBe("1,089");
});

test("values over the target", async ({ page, api }) => {
  await api.setTargets({ kcal: 1000, protein: 40, carbs: 240, fat: 35 });
  await api.log(...FULL_DAY);
  const day = await api.today();
  expect(day.kcal.remaining).toBe(-111);
  await openToday(page);

  const energy = dailyStack(page);
  await expect(energy).toContainText("111 kcal over");
  await expect(energy.locator("p", { hasText: "kcal over" }).locator("svg")).toHaveCount(1);
  await expect(energy.getByRole("progressbar", { name: "Energy" })).toHaveAttribute("aria-valuetext", "111%");
  await expect(macro(page, "Protein")).toContainText(`${Math.abs(day.protein.remaining!)} g over`);
  await expect(macro(page, "Carbs")).toContainText("g left");
  await expect(macro(page, "Carbs").locator("svg")).toHaveCount(0);
});

test("only some targets", async ({ page, api }) => {
  await api.setTargets({ protein: 150 });
  await api.log(...FULL_DAY);
  await openToday(page);
  await expect(page.getByText("No targets are set.")).toBeHidden();
  await expect(dailyStack(page).getByText("1,111 kcal eaten", { exact: true })).toBeVisible();
  await expect(macro(page, "Protein")).toContainText("g left");
  await expect(macro(page, "Fat")).toContainText("g eaten");
  await expect(macro(page, "Fat")).not.toContainText(" of ");
  await expect(page.getByRole("progressbar")).toHaveCount(1);
});

test("no connection keeps the data, marked as old, until trying again works", async ({ page, api, context }) => {
  await api.log(FULL_DAY[2]!);
  await openToday(page);
  const time = await page.locator("footer time").textContent();
  await context.setOffline(true);
  await page.getByRole("button", { name: "Refresh" }).click();

  const alert = page.getByRole("alert").filter({ hasText: "Sammich cannot be reached." });
  await expect(alert).toContainText(`You see old data from ${time}.`);
  await expect(page.getByText("Old data", { exact: true })).toBeVisible();
  await expect(page.getByText("Banana")).toBeVisible();
  await expect(page.locator("footer time")).toHaveText(time!);

  await reconnectInVain(page);
  await api.log(FULL_DAY[3]!);
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(page.getByText("Example Lentil Soup")).toBeVisible();
  await expect(alert).toBeHidden();
  await expect(page.getByText("Old data", { exact: true })).toBeHidden();
});

test("error 500 with and without data", async ({ page, api, apiRequests }) => {
  await api.log(FULL_DAY[2]!);
  await withServerError(async () => {
    await page.goto("/");
    await submitPassword(page, ownerPassword());
    await expect(page.getByRole("alert").filter({ hasText: "The server has a problem." })).toBeVisible();
    expect((await apiRequests.at(-1)?.response())?.status()).toBe(500);
    await expect(page.getByText("As of")).toBeHidden();
  });
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(page.getByText("Banana")).toBeVisible();
  await expect(page.getByRole("heading", { name: "Today", exact: true })).toBeFocused();

  await withServerError(async () => {
    await page.getByRole("button", { name: "Refresh" }).click();
    await expect(page.getByRole("alert").filter({ hasText: "The server has a problem." })).toBeVisible();
    await expect(page.getByText("Old data", { exact: true })).toBeVisible();
    await expect(page.getByText("Banana")).toBeVisible();
  });
});

test("returning to the tab updates at most every 30 seconds", async ({ page, api, apiRequests }) => {
  await page.clock.install();
  await openToday(page);
  await api.log(FULL_DAY[2]!);
  apiRequests.length = 0;

  await returnToTab(page);
  await page.waitForTimeout(300);
  expect(apiRequests).toHaveLength(0);

  await page.clock.fastForward("00:31");
  await returnToTab(page);
  await returnToTab(page);
  await expect(page.getByText("Banana")).toBeVisible();
  await page.waitForTimeout(300);
  // The summary for the date, and the day.
  expect(apiRequests).toHaveLength(2);
});

test("data of yesterday is never shown as today", async ({ page, api, context }) => {
  await api.log(FULL_DAY[2]!);
  await page.clock.install();
  await openToday(page);
  await expect(page.getByText("Banana")).toBeVisible();
  await context.setOffline(true);
  await page.clock.fastForward("24:00:00");
  await expect(page.getByRole("alert").filter({ hasText: "Sammich cannot be reached." })).toBeVisible();
  await expect(page.getByText("Banana")).toBeHidden();
  await expect(page.getByText("As of")).toBeHidden();
});

for (const locale of ["de-DE", "en-US"]) {
  test.describe(`in ${locale}`, () => {
    test.use({ locale });

    test("all numbers equal the answer of the API", async ({ page, api }) => {
      await api.setTargets({ ...TARGETS, carbs: undefined, fat: 30.5 });
      await api.log(...FULL_DAY);
      const answer = page.waitForResponse((response) => response.url().includes("/api/v1/days/") && response.ok());
      await openToday(page);
      const day: Day = await (await answer).json();

      const numbers = (text: string) => text.match(/\d[\d.,:/]*/g) ?? [];
      const number = (value: number | null) => new Intl.NumberFormat(locale).format(value!);
      const positive = (value: number | null) => number(value).replace(/^-/, "");
      const time = (instant: string) =>
        new Intl.DateTimeFormat(locale, { timeZone: day.timezone, hour: "numeric", minute: "2-digit" }).format(
          new Date(instant),
        );
      const [year, month, date] = day.date.split("-");
      const values = [day.kcal, day.protein, day.carbs, day.fat];
      const expected = [
        locale === "de-DE" ? `${date}.${month}.${year}` : `${month}/${date}/${year}`,
        // The card starts with what was eaten and the percentage. What remains is inside of the ring.
        ...[number(day.kcal.consumed), number(day.kcal.target), String(day.kcal.percent), positive(day.kcal.remaining)],
        ...[day.protein, day.carbs, day.fat].flatMap((value) =>
          value.target === null
            ? [number(value.consumed)]
            : [positive(value.remaining), number(value.consumed), number(value.target)],
        ),
        ...day.entries.flatMap((entry) => [
          time(entry.eatenAt),
          ...(entry.amount === null ? [] : [number(entry.amount)]),
          number(entry.kcal),
          number(entry.protein),
          number(entry.carbs),
          number(entry.fat),
        ]),
        time(day.updatedAt),
      ].flatMap(numbers);

      expect(day.fat.remaining).toBeLessThan(0);
      expect(numbers(await main(page).innerText())).toEqual(expected);
      expect(expected).toContain(locale === "de-DE" ? "1.111" : "1,111");
      expect(expected).toContain(locale === "de-DE" ? "187,5" : "187.5");
      for (const [index, value] of values.filter(({ percent }) => percent !== null).entries()) {
        const text = await page.getByRole("progressbar").nth(index).getAttribute("aria-valuetext");
        expect(numbers(text!)).toEqual([String(value.percent)]);
      }
    });
  });
}
