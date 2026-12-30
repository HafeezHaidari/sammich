import type { Page } from "@playwright/test";
import {
  type Api,
  blockAddress,
  endSessions,
  expect,
  FULL_DAY,
  openToday,
  submitPassword,
  TARGETS,
  withServerError,
} from "./fixtures";
import { ownerPassword } from "./stack";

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
    name: "not-found",
    show: async (page) => {
      expect((await page.goto("/unknown"))?.status()).toBe(404);
      await expect(page.getByRole("heading", { name: "Page not found" })).toBeVisible();
    },
  },
];
