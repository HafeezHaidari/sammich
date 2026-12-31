import type { Page } from "@playwright/test";
import {
  acceptCopying,
  addDays,
  answerAsApp,
  type Api,
  blockAddress,
  decide,
  difficultDay,
  endSessions,
  expect,
  FULL_DAY,
  logWeek,
  loseAnswer,
  loseDecision,
  mondayOf,
  openConnect,
  openEntry,
  openHistory,
  openTargets,
  openToday,
  openTokens,
  refuseCopying,
  registerApp,
  returnToTab,
  setPastTargets,
  submitPassword,
  TARGETS,
  withoutRefresh,
  withServerError,
} from "./fixtures";
import { ownerPassword } from "./stack";

async function changeAmount(page: Page, amount: string): Promise<void> {
  const dialog = await openEntry(page, "Example Skyr");
  await dialog.getByLabel("Amount").fill(amount);
  await dialog.getByRole("button", { name: "Save" }).click();
}

/** What a visit without a connection looks like. offline.spec.ts shows that the page itself opens then. */
async function openWithoutApi(page: Page): Promise<void> {
  await page.route("**/api/**", (route) => route.abort());
  await page.reload();
  await expect(page.getByText("Sammich cannot be reached.")).toBeVisible();
}

const saveTargets = (page: Page) => page.getByRole("button", { name: "Save targets" }).click();

async function createToken(page: Page, label: string): Promise<void> {
  await page.getByLabel("Label").fill(label);
  await page.getByRole("button", { name: "Create token" }).click();
}

/** The most characters a label can have, without a place to break, in another direction, and with HTML in it. */
export const DIFFICULT_LABELS = [
  "W".repeat(100),
  "هاتف المطبخ القديم ".repeat(6).slice(0, 99) + "ة",
  '<img src="x" onerror="document.title = 1"><b>bold</b> & &amp;',
  "廚房裡的舊手機".repeat(15).slice(0, 100),
];

/**
 * Holds the decision back for 10 seconds, without an invented answer. The server refuses it then, so the buttons can be
 * used again, which is what the check of all controls waits for.
 */
async function holdDecision(page: Page, name: "Allow" | "Refuse"): Promise<void> {
  await openConnect(page);
  await blockAddress(page);
  endSessions();
  await page.route("**/api/v1/connections/*", (route) => {
    // The test may be over by then.
    setTimeout(() => void route.continue().catch(() => {}), 10_000);
  });
  await decide(page, name);
}

/** The most characters a name can have, without a place to break, and names that look like something else. */
export const DIFFICULT_APPS = {
  "html-name": { name: '<img src="x" onerror="document.title = 1"><b>bold</b> & &amp;' },
  "long-name": { name: "W".repeat(100) },
  "right-to-left-name": { name: "تطبيق المساعد الذكي ".repeat(6).slice(0, 99) + "ة" },
  "stacked-name": { name: `e${"\u0301".repeat(99)}` },
  "name-like-a-host": { name: "claude.ai" },
  "no-name": { name: null },
  "long-host": {
    redirectUri: `https://${"w".repeat(63)}.${"example-".repeat(7)}example.${"m".repeat(63)}.${"x".repeat(53)}.example/callback`,
  },
  "foreign-letters": { redirectUri: "https://xn--bcher-kva.xn--fiqs8s.example.org/callback" },
} as const;

/** A day in the past for the history, and what it has. */
const PAST_DAY = "2026-03-11";
async function openPastDay(page: Page, api: Api): Promise<void> {
  setPastTargets("2026-03-01", TARGETS);
  await api.logOn(PAST_DAY, ...FULL_DAY);
  await openHistory(page, `?date=${PAST_DAY}`);
}

/** Shows every state of every screen, for the checks that apply to all of them. */
export const STATES: { name: string; show: (page: Page, api: Api) => Promise<void> }[] = [
  {
    name: "login",
    show: async (page) => {
      await page.goto("/");
      await expect(page.getByLabel("Owner password")).toBeVisible();
    },
  },
  {
    name: "login-password-shown",
    show: async (page) => {
      await page.goto("/");
      await page.getByLabel("Owner password").fill("wrong example");
      await page.getByRole("button", { name: "Show password" }).click();
      await expect(page.getByRole("button", { name: "Hide password" })).toBeVisible();
    },
  },
  {
    name: "login-wrong-password",
    show: async (page) => {
      await page.goto("/");
      await submitPassword(page, "wrong example");
      await expect(page.getByText("The password is wrong.")).toBeVisible();
    },
  },
  {
    name: "login-blocked",
    show: async (page) => {
      await blockAddress(page);
      await page.goto("/");
      await submitPassword(page, ownerPassword());
      await expect(page.getByText("Too many failed attempts")).toBeVisible();
    },
  },
  {
    name: "login-unreachable",
    show: async (page) => {
      await page.goto("/");
      await expect(page.getByLabel("Owner password")).toBeVisible();
      await page.context().setOffline(true);
      await submitPassword(page, ownerPassword());
      await expect(page.getByText("Sammich cannot be reached.")).toBeVisible();
    },
  },
  {
    name: "login-session-ended",
    show: async (page) => {
      await openToday(page);
      endSessions();
      await page.getByRole("button", { name: "Refresh" }).click();
      await expect(page.getByText("Your session has ended.")).toBeVisible();
    },
  },
  {
    name: "login-logged-out",
    show: async (page) => {
      await openToday(page);
      await page.getByRole("button", { name: "Log out" }).click();
      await expect(page.getByText("You are logged out.")).toBeVisible();
    },
  },
  {
    name: "today-loading",
    show: async (page) => {
      // Only holds the request back. It never gets an invented answer.
      await page.route("**/api/v1/summary/today", () => {});
      await page.goto("/");
      await expect(page.getByText("Loading …")).toBeVisible();
    },
  },
  {
    name: "today-empty",
    show: async (page) => {
      await openToday(page);
      await expect(page.getByText("Nothing is logged for today yet.")).toBeVisible();
    },
  },
  {
    name: "today-full",
    show: async (page, api) => {
      await api.setTargets(TARGETS);
      await api.log(...FULL_DAY);
      await openToday(page);
    },
  },
  {
    name: "today-over-target",
    show: async (page, api) => {
      await api.setTargets({ kcal: 1000, protein: 40, carbs: 240, fat: 35 });
      await api.log(...FULL_DAY);
      await openToday(page);
      await expect(page.getByText("kcal over")).toBeVisible();
    },
  },
  {
    name: "today-nothing-eaten",
    show: async (page, api) => {
      await api.setTargets(TARGETS);
      await openToday(page);
      await expect(page.getByText("2,200 kcal left")).toBeVisible();
    },
  },
  {
    name: "today-at-target",
    show: async (page, api) => {
      await api.setTargets({ kcal: 1000, protein: 50, carbs: 100, fat: 40 });
      await api.log({ name: "Example day", kcal: 1000, protein: 50, carbs: 100, fat: 40, time: "12:00" });
      await openToday(page);
      await expect(page.getByText("0 kcal left", { exact: true })).toBeVisible();
    },
  },
  {
    name: "today-far-over-target",
    show: async (page, api) => {
      await api.setTargets({ kcal: 1000, protein: 50, carbs: 100, fat: 40 });
      await api.log({ name: "Example day", kcal: 2500, protein: 125, carbs: 250, fat: 100, time: "12:00" });
      await openToday(page);
      await expect(page.getByRole("progressbar", { name: "Energy" })).toHaveAttribute("aria-valuetext", "250%");
    },
  },
  {
    name: "today-difficult-day",
    show: async (page, api) => {
      await api.setTargets({ kcal: 100_000, protein: 12_345.5, carbs: 1000, fat: 10_000 });
      await api.log(...difficultDay(20));
      await openToday(page);
      await expect(page.getByRole("listitem")).toHaveCount(20);
    },
  },
  {
    name: "today-some-targets",
    show: async (page, api) => {
      await api.setTargets({ protein: 150 });
      await api.log(...FULL_DAY);
      await openToday(page);
    },
  },
  {
    name: "today-old-unreachable",
    show: async (page, api) => {
      await api.setTargets(TARGETS);
      await api.log(...FULL_DAY);
      await openToday(page);
      await page.context().setOffline(true);
      await page.getByRole("button", { name: "Refresh" }).click();
      await expect(page.getByText("Old data", { exact: true })).toBeVisible();
    },
  },
  {
    name: "today-server-error",
    show: async (page) => {
      await withServerError(async () => {
        await page.goto("/");
        await submitPassword(page, ownerPassword());
        await expect(page.getByText("The server has a problem.")).toBeVisible();
      });
    },
  },
  {
    name: "today-unreachable",
    show: async (page) => {
      await openToday(page);
      await page.evaluate(() => localStorage.clear());
      await openWithoutApi(page);
      await expect(page.getByText("As of")).toHaveCount(0);
    },
  },
  {
    name: "today-stored",
    show: async (page, api) => {
      await api.setTargets(TARGETS);
      await api.log(...FULL_DAY);
      await openToday(page);
      await openWithoutApi(page);
      await expect(page.getByText("Old data", { exact: true })).toBeVisible();
    },
  },
  {
    name: "today-stored-empty",
    show: async (page) => {
      await openToday(page);
      await openWithoutApi(page);
      await expect(page.getByText("Old data", { exact: true })).toBeVisible();
    },
  },
  {
    name: "today-stored-server-error",
    show: async (page, api) => {
      await api.log(...FULL_DAY);
      await openToday(page);
      await withServerError(async () => {
        await page.reload();
        await expect(page.getByText("The server has a problem.")).toBeVisible();
      });
      await expect(page.getByText("Old data", { exact: true })).toBeVisible();
    },
  },
  {
    name: "today-logout-failed",
    show: async (page) => {
      await openToday(page);
      await page.context().setOffline(true);
      await page.getByRole("button", { name: "Log out" }).click();
      await expect(page.getByText("You are still logged in.")).toBeVisible();
      await expect(page.getByRole("button", { name: "Try again" })).toHaveCount(0);
    },
  },
  {
    name: "today-entry-changed",
    show: async (page, api) => {
      await api.setTargets(TARGETS);
      await api.log(...FULL_DAY);
      await openToday(page);
      await changeAmount(page, "300");
      await expect(page.getByText("The entry was changed.")).toBeVisible();
      await expect(page.getByText("300 g")).toBeVisible();
    },
  },
  {
    name: "today-entry-moved",
    show: async (page, api) => {
      await api.log(...FULL_DAY);
      const { date } = await api.today();
      await openToday(page);
      const dialog = await openEntry(page, "Banana");
      await dialog.getByLabel("Date").fill(addDays(date, -1));
      await dialog.getByRole("button", { name: "Save" }).click();
      await expect(page.getByText("It is now on")).toBeVisible();
      await expect(page.getByRole("listitem")).toHaveCount(4);
    },
  },
  {
    name: "today-entry-gone",
    show: async (page, api) => {
      await api.log(FULL_DAY[0]!);
      await openToday(page);
      await openEntry(page, "Example Skyr");
      await api.deleteEntry((await api.today()).entries[0]!.id);
      await page.getByRole("dialog").getByLabel("Amount").fill("300");
      await page.getByRole("dialog").getByRole("button", { name: "Save" }).click();
      await expect(page.getByText("This entry no longer exists.")).toBeVisible();
      await expect(page.getByRole("listitem")).toHaveCount(0);
    },
  },
  {
    name: "today-changed-but-old",
    show: async (page, api) => {
      await api.setTargets(TARGETS);
      await api.log(...FULL_DAY);
      await openToday(page);
      await withoutRefresh(page, async () => {
        await changeAmount(page, "300");
        await expect(page.getByText("Your change was saved, but you see old data")).toBeVisible();
      });
    },
  },
  {
    name: "entry-product",
    show: async (page, api) => {
      await api.setTargets(TARGETS);
      await api.log(...FULL_DAY);
      await openToday(page);
      await openEntry(page, "Example Skyr");
    },
  },
  {
    name: "entry-estimate",
    show: async (page, api) => {
      await api.log(...FULL_DAY);
      await openToday(page);
      await openEntry(page, "Slice of birthday cake at the office");
    },
  },
  {
    name: "entry-invalid",
    show: async (page, api) => {
      await api.log(...FULL_DAY);
      await openToday(page);
      const dialog = await openEntry(page, "Banana");
      await dialog.getByLabel("Energy").fill("1.234");
      await dialog.getByLabel("Fat").fill("");
      await dialog.getByLabel("Date").fill("");
      await dialog.getByRole("button", { name: "Save" }).click();
      await expect(dialog.getByText("Enter only digits")).toBeVisible();
      await expect(dialog.getByText("Enter a date and a time.")).toBeVisible();
    },
  },
  {
    name: "entry-rejected",
    show: async (page, api) => {
      await api.log(...FULL_DAY);
      await openToday(page);
      const dialog = await openEntry(page, "Example Skyr");
      await dialog.getByLabel("Amount").fill("20000");
      await dialog.getByRole("button", { name: "Save" }).click();
      await expect(dialog.getByText("Amount must be at most")).toBeVisible();
    },
  },
  {
    name: "entry-unreachable",
    show: async (page, api) => {
      await api.log(...FULL_DAY);
      await openToday(page);
      const dialog = await openEntry(page, "Example Skyr");
      await dialog.getByLabel("Amount").fill("300");
      await page.context().setOffline(true);
      await dialog.getByRole("button", { name: "Save" }).click();
      await expect(dialog.getByText("Sammich cannot be reached.")).toBeVisible();
    },
  },
  {
    name: "entry-saving",
    show: async (page, api) => {
      await api.log(...FULL_DAY);
      await openToday(page);
      // Only holds the request back. It never gets an invented answer.
      await page.route("**/api/v1/entries/*", () => {});
      const dialog = await openEntry(page, "Example Skyr");
      await dialog.getByLabel("Amount").fill("300");
      await dialog.getByRole("button", { name: "Save" }).click();
      await expect(dialog.getByText("Saving …")).toBeVisible();
    },
  },
  {
    name: "entry-delete",
    show: async (page, api) => {
      await api.log(...FULL_DAY);
      await openToday(page);
      const dialog = await openEntry(page, "Slice of birthday cake at the office");
      await dialog.getByRole("button", { name: "Delete entry" }).click();
      await expect(dialog.getByText("This cannot be undone.")).toBeVisible();
    },
  },
  {
    name: "entry-delete-failed",
    show: async (page, api) => {
      await api.log(...FULL_DAY);
      await openToday(page);
      const dialog = await openEntry(page, "Banana");
      await dialog.getByRole("button", { name: "Delete entry" }).click();
      await page.context().setOffline(true);
      await dialog.getByRole("button", { name: "Yes, delete" }).click();
      await expect(dialog.getByText("Sammich cannot be reached.")).toBeVisible();
    },
  },
  {
    name: "today-entry-deleted",
    show: async (page, api) => {
      await api.log(...FULL_DAY);
      await openToday(page);
      const dialog = await openEntry(page, "Banana");
      await dialog.getByRole("button", { name: "Delete entry" }).click();
      await dialog.getByRole("button", { name: "Yes, delete" }).click();
      await expect(page.getByText("The entry was deleted.")).toBeVisible();
      await expect(page.getByRole("listitem")).toHaveCount(4);
    },
  },
  {
    name: "history-loading",
    show: async (page) => {
      await page.route("**/api/v1/summary/today", () => {});
      await page.goto("/history");
      await expect(page.getByText("Loading …")).toBeVisible();
    },
  },
  {
    name: "history-week",
    show: async (page, api) => {
      await openHistory(page, `?week=${await logWeek(api)}`);
      await expect(page.getByRole("listitem")).toHaveCount(7);
    },
  },
  {
    name: "history-current-week",
    show: async (page, api) => {
      await api.setTargets(TARGETS);
      await api.log(...FULL_DAY);
      await openHistory(page);
      await expect(page.getByRole("listitem").first()).toContainText("Today");
    },
  },
  {
    name: "history-week-not-started",
    show: async (page, api) => {
      await openHistory(page, `?week=${addDays(mondayOf((await api.today()).date), 7)}`);
      await expect(page.getByText("This week has not started yet.")).toBeVisible();
    },
  },
  {
    name: "history-week-old",
    show: async (page, api) => {
      await openHistory(page, `?week=${await logWeek(api)}`);
      await page.context().setOffline(true);
      await page.getByRole("button", { name: "Refresh" }).click();
      await expect(page.getByText("Old data", { exact: true })).toBeVisible();
    },
  },
  {
    name: "history-week-server-error",
    show: async (page) => {
      await withServerError(async () => {
        await page.goto("/history");
        await submitPassword(page, ownerPassword());
        await expect(page.getByText("The server has a problem.")).toBeVisible();
      });
    },
  },
  {
    name: "history-week-unreachable",
    show: async (page) => {
      await withoutRefresh(page, async () => {
        await page.goto("/history");
        await expect(page.getByText("Sammich cannot be reached.")).toBeVisible();
      });
    },
  },
  {
    name: "history-week-blocked",
    show: async (page) => {
      await openHistory(page);
      await blockAddress(page);
      endSessions();
      await page.reload();
      await expect(page.getByText("Too many failed attempts")).toBeVisible();
    },
  },
  {
    name: "history-invalid-address",
    show: async (page) => {
      await page.goto("/history?date=2026-02-30");
      await expect(page.getByText("This address is not valid.")).toBeVisible();
    },
  },
  {
    name: "history-day",
    show: openPastDay,
  },
  {
    name: "history-day-empty",
    show: async (page) => {
      await openHistory(page, `?date=${PAST_DAY}`);
      await expect(page.getByText("There are no targets for this day.")).toBeVisible();
      await expect(page.getByText("Nothing is logged for this day.")).toBeVisible();
    },
  },
  {
    name: "history-day-old",
    show: async (page, api) => {
      await openPastDay(page, api);
      await page.context().setOffline(true);
      await page.getByRole("button", { name: "Refresh" }).click();
      await expect(page.getByText("Old data", { exact: true })).toBeVisible();
    },
  },
  {
    name: "history-day-server-error",
    show: async (page) => {
      await withServerError(async () => {
        await page.goto(`/history?date=${PAST_DAY}`);
        await submitPassword(page, ownerPassword());
        await expect(page.getByText("The server has a problem.")).toBeVisible();
      });
    },
  },
  {
    name: "history-day-entry",
    show: async (page, api) => {
      await openPastDay(page, api);
      await openEntry(page, "Example Skyr");
    },
  },
  {
    name: "history-day-entry-moved",
    show: async (page, api) => {
      await openPastDay(page, api);
      const dialog = await openEntry(page, "Banana");
      await dialog.getByLabel("Date").fill(addDays(PAST_DAY, 1));
      await dialog.getByRole("button", { name: "Save" }).click();
      await expect(page.getByText("It is now on")).toBeVisible();
      await expect(page.getByRole("listitem")).toHaveCount(4);
    },
  },
  {
    name: "targets-loading",
    show: async (page) => {
      await page.route("**/api/v1/targets/history", () => {});
      await page.goto("/targets");
      await expect(page.getByText("Loading …")).toBeVisible();
    },
  },
  {
    name: "targets-none",
    show: async (page) => {
      await openTargets(page);
      await expect(page.getByText("No targets are set for today.")).toBeVisible();
    },
  },
  {
    name: "targets-full",
    show: async (page, api) => {
      const { date } = await api.today();
      await api.setTargets(TARGETS);
      await api.setTargets({ kcal: 2000, protein: 140.5, effectiveFrom: addDays(date, 7) });
      await api.setTargets({ effectiveFrom: addDays(date, 30) });
      await openTargets(page);
      await expect(page.getByRole("listitem")).toHaveCount(2);
    },
  },
  {
    name: "targets-saved",
    show: async (page) => {
      await openTargets(page);
      await page.getByLabel("Protein").fill("150");
      await saveTargets(page);
      await expect(page.getByText("The targets were saved.")).toBeVisible();
      await expect(page.getByText("Since")).toBeVisible();
    },
  },
  {
    name: "targets-warnings",
    show: async (page) => {
      await openTargets(page);
      for (const [label, value] of [["Energy", "1000"], ["Protein", "150"], ["Carbs", "240"], ["Fat", "70"]] as const) {
        await page.getByLabel(label).fill(value);
      }
      await saveTargets(page);
      await expect(page.getByText("The kcal target does not fit")).toBeVisible();
      await expect(page.getByText("The kcal target is below")).toBeVisible();
    },
  },
  {
    name: "targets-invalid",
    show: async (page, api) => {
      await api.setTargets(TARGETS);
      await openTargets(page);
      await page.getByLabel("Energy").fill("2,200");
      await page.getByLabel("Start", { exact: true }).selectOption("later");
      await saveTargets(page);
      await expect(page.getByText("Enter only digits")).toBeVisible();
      await expect(page.getByText("Enter a start date.")).toBeVisible();
    },
  },
  {
    name: "targets-rejected",
    show: async (page, api) => {
      await openTargets(page);
      await page.getByLabel("Energy").fill("500");
      await page.getByLabel("Start", { exact: true }).selectOption("later");
      await page.getByLabel("Start date").fill(addDays((await api.today()).date, -1));
      await saveTargets(page);
      await expect(page.getByText("Energy must be at least 800")).toBeVisible();
      await expect(page.getByText("The start date must be between")).toBeVisible();
    },
  },
  {
    name: "targets-unreachable",
    show: async (page) => {
      await openTargets(page);
      await page.getByLabel("Protein").fill("150");
      await page.context().setOffline(true);
      await saveTargets(page);
      const form = page.getByRole("region", { name: "Change targets" });
      await expect(form.getByText("Sammich cannot be reached.")).toBeVisible();
      await expect(page.getByText("You see old data.")).toBeVisible();
    },
  },
  {
    name: "targets-old-not-edited",
    show: async (page, api) => {
      await api.setTargets(TARGETS);
      await page.clock.install();
      await openTargets(page);
      await page.clock.fastForward("00:31");
      await withoutRefresh(page, async () => {
        await returnToTab(page);
        await expect(page.getByText("You see old data.")).toBeVisible();
        await saveTargets(page);
        await expect(page.getByText("You have not edited anything")).toBeVisible();
      });
    },
  },
  {
    name: "targets-saved-but-old",
    show: async (page, api) => {
      await api.setTargets(TARGETS);
      await openTargets(page);
      await withoutRefresh(page, async () => {
        await page.getByLabel("Protein").fill("160");
        await saveTargets(page);
        await expect(page.getByText("Your change was saved, but you see old data.")).toBeVisible();
      });
    },
  },
  {
    name: "targets-server-error",
    show: async (page) => {
      await withServerError(async () => {
        await page.goto("/targets");
        await submitPassword(page, ownerPassword());
        await expect(page.getByText("The server has a problem.")).toBeVisible();
      }, "targets");
    },
  },
  {
    name: "targets-remove",
    show: async (page, api) => {
      await api.setTargets({ protein: 150 });
      await openTargets(page);
      await page.getByLabel("Protein").fill("");
      await saveTargets(page);
      await expect(page.getByRole("dialog", { name: "Remove all targets?" })).toBeVisible();
    },
  },
  {
    name: "targets-removed",
    show: async (page, api) => {
      await api.setTargets({ protein: 150 });
      await openTargets(page);
      await page.getByLabel("Protein").fill("");
      await saveTargets(page);
      await page.getByRole("button", { name: "Yes, remove" }).click();
      await expect(page.getByText("The targets were removed.")).toBeVisible();
      await expect(page.getByText("No targets are set for today.")).toBeVisible();
    },
  },
  {
    name: "targets-delete",
    show: async (page, api) => {
      await api.setTargets({ ...TARGETS, effectiveFrom: addDays((await api.today()).date, 7) });
      await openTargets(page);
      await page.getByRole("button", { name: "Delete From" }).click();
      await expect(page.getByText("This cannot be undone.")).toBeVisible();
    },
  },
  {
    name: "targets-delete-failed",
    show: async (page, api) => {
      await api.setTargets({ ...TARGETS, effectiveFrom: addDays((await api.today()).date, 7) });
      await openTargets(page);
      await page.getByRole("button", { name: "Delete From" }).click();
      await page.context().setOffline(true);
      await page.getByRole("button", { name: "Yes, delete" }).click();
      await expect(page.getByText("Sammich cannot be reached.")).toBeVisible();
    },
  },
  {
    name: "targets-deleted",
    show: async (page, api) => {
      await api.setTargets({ ...TARGETS, effectiveFrom: addDays((await api.today()).date, 7) });
      await openTargets(page);
      await page.getByRole("button", { name: "Delete From" }).click();
      await page.getByRole("button", { name: "Yes, delete" }).click();
      await expect(page.getByText("were deleted.")).toBeVisible();
      await expect(page.getByText("None are planned.")).toBeVisible();
    },
  },
  {
    name: "tokens-loading",
    show: async (page) => {
      await page.route("**/api/v1/tokens", () => {});
      await page.goto("/tokens");
      await expect(page.getByText("Loading …")).toBeVisible();
    },
  },
  {
    name: "tokens-unreachable",
    show: async (page) => {
      await withoutRefresh(page, async () => {
        await page.goto("/tokens");
        await expect(page.getByText("Sammich cannot be reached.")).toBeVisible();
      });
    },
  },
  {
    name: "tokens-list",
    show: async (page, api) => {
      await api.createToken("ASSISTANT", "Claude");
      await api.createToken("SHORTCUT", "Example phone");
      await api.createToken("WIDGET", "iPhone widget");
      await openTokens(page);
      await expect(page.getByRole("listitem")).toHaveCount(5);
    },
  },
  {
    name: "tokens-difficult-labels",
    show: async (page, api) => {
      for (const label of DIFFICULT_LABELS) {
        await api.createToken("WIDGET", label);
      }
      await openTokens(page);
      await expect(page.getByRole("listitem")).toHaveCount(6);
    },
  },
  {
    name: "tokens-creating",
    show: async (page) => {
      await openTokens(page);
      // Only holds the request back. It never gets an invented answer.
      await page.route("**/api/v1/tokens", () => {});
      await createToken(page, "iPhone widget");
      await expect(page.getByText("Creating …")).toBeVisible();
    },
  },
  {
    name: "tokens-created",
    show: async (page) => {
      await openTokens(page);
      await createToken(page, "iPhone widget");
      await expect(page.getByRole("dialog", { name: "Your new token" })).toBeVisible();
      await expect(page.locator("li")).toHaveCount(3);
    },
  },
  {
    name: "tokens-created-difficult-label",
    show: async (page) => {
      await openTokens(page);
      await createToken(page, DIFFICULT_LABELS[1]!);
      await expect(page.getByRole("dialog", { name: "Your new token" })).toBeVisible();
    },
  },
  {
    name: "tokens-copied",
    show: async (page) => {
      await acceptCopying(page);
      await openTokens(page);
      await createToken(page, "iPhone widget");
      await page.getByRole("button", { name: "Copy token" }).click();
      await expect(page.getByText("The token was copied.")).toBeVisible();
    },
  },
  {
    name: "tokens-copy-refused",
    show: async (page) => {
      await refuseCopying(page);
      await openTokens(page);
      await createToken(page, "iPhone widget");
      await page.getByRole("button", { name: "Copy token" }).click();
      await expect(page.getByText("This browser did not allow copying.")).toBeVisible();
    },
  },
  {
    name: "tokens-rejected",
    show: async (page) => {
      await openTokens(page);
      await createToken(page, "x".repeat(101));
      await expect(page.getByText("Label must have at most 100 characters.")).toBeVisible();
    },
  },
  {
    name: "tokens-no-answer",
    show: async (page) => {
      await openTokens(page);
      await loseAnswer(page);
      await createToken(page, "iPhone widget");
      await expect(page.getByText("No clear answer came from the server.")).toBeVisible();
      await expect(page.getByRole("listitem")).toHaveCount(3);
    },
  },
  {
    name: "tokens-no-answer-old-list",
    show: async (page) => {
      await openTokens(page);
      await page.context().setOffline(true);
      await createToken(page, DIFFICULT_LABELS[0]!);
      await expect(page.getByText("No clear answer came from the server.")).toBeVisible();
      await expect(page.getByText("You see an old list.")).toBeVisible();
    },
  },
  {
    name: "tokens-server-error",
    show: async (page) => {
      await openTokens(page);
      await withServerError(async () => {
        await createToken(page, "iPhone widget");
        await expect(page.getByText("No clear answer came from the server.")).toBeVisible();
        await expect(page.getByText("The server has a problem.")).toBeVisible();
      }, "access_token");
    },
  },
  {
    name: "tokens-created-but-old-list",
    show: async (page) => {
      await openTokens(page);
      await withoutRefresh(page, async () => {
        await createToken(page, "iPhone widget");
        await page.getByRole("button", { name: "Close" }).click();
        await expect(page.getByText("Your change was saved, but you see an old list.")).toBeVisible();
      });
    },
  },
  {
    name: "tokens-revoke",
    show: async (page, api) => {
      await api.createToken("WIDGET", "iPhone widget");
      await openTokens(page);
      await page.getByRole("button", { name: "Revoke iPhone widget" }).click();
      await expect(page.getByText("This cannot be undone.")).toBeVisible();
    },
  },
  {
    name: "tokens-revoke-difficult-label",
    show: async (page, api) => {
      await api.createToken("WIDGET", DIFFICULT_LABELS[1]!);
      await openTokens(page);
      await page.getByRole("button", { name: "Revoke هاتف" }).click();
      await expect(page.getByText("This cannot be undone.")).toBeVisible();
    },
  },
  {
    name: "tokens-revoke-login",
    show: async (page) => {
      await openTokens(page);
      await page.getByRole("button", { name: "Revoke Dashboard" }).first().click();
      await expect(page.getByText("It may be the one you are using now.")).toBeVisible();
    },
  },
  {
    name: "tokens-revoke-failed",
    show: async (page, api) => {
      await api.createToken("WIDGET", "iPhone widget");
      await openTokens(page);
      await page.getByRole("button", { name: "Revoke iPhone widget" }).click();
      await page.context().setOffline(true);
      await page.getByRole("button", { name: "Yes, revoke" }).click();
      await expect(page.getByText("Sammich cannot be reached.")).toBeVisible();
    },
  },
  {
    name: "tokens-revoked",
    show: async (page, api) => {
      await api.createToken("WIDGET", "iPhone widget");
      await openTokens(page);
      await page.getByRole("button", { name: "Revoke iPhone widget" }).click();
      await page.getByRole("button", { name: "Yes, revoke" }).click();
      await expect(page.getByText("was revoked.")).toBeVisible();
      await expect(page.getByRole("listitem")).toHaveCount(2);
    },
  },
  {
    name: "tokens-already-revoked",
    show: async (page, api) => {
      await api.createToken("WIDGET", "iPhone widget");
      await openTokens(page);
      await api.revokeToken((await api.tokens()).find(({ kind }) => kind === "WIDGET")!.id);
      await page.getByRole("button", { name: "Revoke iPhone widget" }).click();
      await page.getByRole("button", { name: "Yes, revoke" }).click();
      await expect(page.getByText("was already revoked")).toBeVisible();
      await expect(page.getByRole("listitem")).toHaveCount(2);
    },
  },
  {
    name: "connect-login",
    show: async (page) => {
      await page.goto((await registerApp(page)).authorizeUrl);
      await expect(page.getByRole("heading", { name: "An app asks for access" })).toBeVisible();
    },
  },
  {
    name: "connect-login-session-ended",
    show: async (page) => {
      await openConnect(page);
      endSessions();
      await decide(page, "Allow");
      await expect(page.getByText("Your session has ended.")).toBeVisible();
    },
  },
  {
    name: "connect-loading",
    show: async (page) => {
      const { authorizeUrl } = await registerApp(page);
      await page.route("**/api/v1/connections/*", () => {});
      await page.goto(authorizeUrl);
      await expect(page.getByText("Loading …")).toBeVisible();
    },
  },
  {
    name: "connect-question",
    show: async (page) => {
      await openConnect(page);
    },
  },
  {
    name: "connect-this-device",
    show: async (page) => {
      await openConnect(page, { redirectUri: "http://localhost:3118/callback" });
      await expect(page.getByText("This is a program on this device")).toBeVisible();
    },
  },
  ...Object.entries(DIFFICULT_APPS).map(([name, options]) => ({
    name: `connect-${name}`,
    show: async (page: Page) => {
      await openConnect(page, options);
    },
  })),
  {
    name: "connect-allowing",
    show: async (page) => {
      await holdDecision(page, "Allow");
      await expect(page.getByText("Allowing …")).toBeVisible();
    },
  },
  {
    name: "connect-refusing",
    show: async (page) => {
      await holdDecision(page, "Refuse");
      await expect(page.getByText("Refusing …")).toBeVisible();
    },
  },
  {
    name: "connect-allowed",
    show: async (page) => {
      await answerAsApp(page, 204);
      await openConnect(page);
      await decide(page, "Allow");
      await expect(page.getByRole("heading", { name: "You have allowed the access" })).toBeVisible();
    },
  },
  {
    name: "connect-refused",
    show: async (page) => {
      await answerAsApp(page, 204);
      await openConnect(page);
      await decide(page, "Refuse");
      await expect(page.getByRole("heading", { name: "You have refused the access" })).toBeVisible();
    },
  },
  {
    name: "connect-ended",
    show: async (page) => {
      await page.goto("/connect");
      await expect(page.getByRole("heading", { name: "There is nothing to decide" })).toBeVisible();
    },
  },
  {
    name: "connect-no-answer",
    show: async (page) => {
      await openConnect(page);
      await loseDecision(page);
      await decide(page, "Allow");
      await expect(page.getByText("The connection to Sammich was lost.")).toBeVisible();
    },
  },
  {
    name: "connect-server-error",
    show: async (page) => {
      await openConnect(page);
      await withServerError(async () => {
        await decide(page, "Allow");
        await expect(page.getByText("The server has a problem.")).toBeVisible();
      }, "oauth_request");
    },
  },
  {
    name: "connect-blocked",
    show: async (page) => {
      await openConnect(page);
      await blockAddress(page);
      endSessions();
      await decide(page, "Allow");
      await expect(page.getByText("Too many failed attempts")).toBeVisible();
    },
  },
  {
    name: "connect-loading-unreachable",
    show: async (page) => {
      const { authorizeUrl } = await registerApp(page);
      await page.route("**/api/v1/connections/*", (route) => route.abort());
      await page.goto(authorizeUrl);
      await expect(page.getByText("Sammich cannot be reached.")).toBeVisible();
    },
  },
  {
    name: "connect-loading-server-error",
    show: async (page) => {
      const { authorizeUrl } = await registerApp(page);
      await page.goto(authorizeUrl);
      await withServerError(async () => {
        await submitPassword(page, ownerPassword());
        await expect(page.getByText("The server has a problem.")).toBeVisible();
      }, "oauth_request");
    },
  },
  {
    name: "connect-loading-blocked",
    show: async (page) => {
      const { authorizeUrl } = await openConnect(page);
      await blockAddress(page);
      endSessions();
      await page.goto(authorizeUrl);
      await expect(page.getByText("Too many failed attempts")).toBeVisible();
    },
  },
  {
    name: "not-found",
    show: async (page) => {
      expect((await page.goto("/unknown"))?.status()).toBe(404);
      await expect(page.getByRole("heading", { name: "Page not found" })).toBeVisible();
    },
  },
];
