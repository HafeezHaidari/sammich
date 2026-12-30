import type { Page, Request } from "@playwright/test";
import {
  addDays,
  type Api,
  endSessions,
  expect,
  loseAnswer,
  openTargets,
  openToday,
  returnToTab,
  submitPassword,
  TARGETS,
  test,
  usDate,
  withoutRefresh,
  withServerError,
} from "./fixtures";
import { ownerPassword } from "./stack";

type Values = Partial<Record<"Energy" | "Protein" | "Carbs" | "Fat", string>>;

const saveButton = (page: Page) => page.getByRole("button", { name: "Save targets" });
const start = (page: Page) => page.getByLabel("Start", { exact: true });
const current = (page: Page) => page.getByRole("region", { name: "Current targets" });
const upcoming = (page: Page) => page.getByRole("region", { name: "Upcoming targets" });
const form = (page: Page) => page.getByRole("region", { name: "Change targets" });
const writes = (requests: Request[]) => requests.filter((request) => ["PUT", "DELETE"].includes(request.method()));

async function fill(page: Page, values: Values): Promise<void> {
  for (const [label, value] of Object.entries(values)) {
    await form(page).getByLabel(label).fill(value);
  }
}

async function expectForm(page: Page, ...values: string[]): Promise<void> {
  for (const [index, label] of ["Energy", "Protein", "Carbs", "Fat"].entries()) {
    await expect(form(page).getByLabel(label)).toHaveValue(values[index]!);
  }
}

/** Compares both lists with what the API says afterwards. */
async function expectScreenToMatch(page: Page, api: Api) {
  const targets = await api.targets();
  const text = (value: number | null, unit: string) =>
    value === null ? "No target" : `${new Intl.NumberFormat("en-US").format(value)} ${unit}`;
  const values = ({ kcal, protein, carbs, fat }: typeof TARGETS | (typeof targets)["upcoming"][number]) =>
    [kcal, protein, carbs, fat].every((value) => value === null)
      ? "No targets"
      : `Energy${text(kcal, "kcal")}Protein${text(protein, "g")}Carbs${text(carbs, "g")}Fat${text(fat, "g")}`;
  await expect(upcoming(page).getByRole("listitem")).toHaveText(
    targets.upcoming.map((item) => `From ${usDate(item.effectiveFrom)}${values(item)}Delete`),
  );
  const isSet = targets.current !== null && values(targets.current) !== "No targets";
  await expect(current(page)).toContainText(
    isSet ? `${values(targets.current!)}Since ${usDate(targets.current!.effectiveFrom)}` : "No targets are set for today.",
  );
  return targets;
}

test("from none to all four, and the today screen shows them", async ({ page, api, apiRequests }) => {
  await openToday(page);
  await expect(page.getByText("ask Claude to suggest some")).toBeVisible();
  await page.getByRole("link", { name: "Set targets" }).click();
  await expect(page).toHaveURL(/\/targets$/);
  await expect(page).toHaveTitle("Targets – Sammich");
  await expect(current(page)).toContainText("No targets are set for today.");
  await expect(upcoming(page)).toContainText("None are planned.");
  await expectForm(page, "", "", "", "");

  await fill(page, { Energy: "2200", Protein: "150,5", Carbs: "240", Fat: "70" });
  await saveButton(page).click();
  const { date } = await api.today();
  await expect(page.getByText(`The targets were saved. They apply from ${usDate(date)} on.`)).toBeVisible();
  // Without a start date, the server decides which day today is.
  expect(writes(apiRequests)[0]!.postDataJSON()).toEqual({ kcal: 2200, protein: 150.5, carbs: 240, fat: 70 });
  await expectForm(page, "2200", "150.5", "240", "70");
  const targets = await expectScreenToMatch(page, api);
  expect(targets.current).toMatchObject({ effectiveFrom: date, kcal: 2200, protein: 150.5, carbs: 240, fat: 70 });

  await page.getByRole("link", { name: "Today" }).click();
  await expect(page.getByRole("region", { name: "Energy" })).toContainText("2,200 kcal left");
  await expect(page.getByText("No targets are set.")).toBeHidden();
  await page.getByRole("link", { name: "Targets" }).click();
  await expectForm(page, "2200", "150.5", "240", "70");
});

test("only some, and replacing them on the same day", async ({ page, api }) => {
  await api.setTargets(TARGETS);
  await openTargets(page);
  await expectForm(page, "2200", "150", "240", "70");
  await fill(page, { Energy: "", Carbs: "", Protein: "160" });
  await saveButton(page).click();
  await expect(current(page)).toContainText("160 g");
  const targets = await expectScreenToMatch(page, api);
  expect(targets.current).toMatchObject({ kcal: null, protein: 160, carbs: null, fat: 70 });
  expect(targets.upcoming).toEqual([]);

  await page.getByRole("link", { name: "Today" }).click();
  await expect(page.getByText("160 g left")).toBeVisible();
  await expect(page.getByRole("region", { name: "Energy" })).toHaveText("0 kcal eaten");
});

test("a later start, replacing it, and deleting it after a confirmation", async ({ page, api, apiRequests }) => {
  await api.setTargets(TARGETS);
  const { date } = await api.today();
  const [soon, later] = [addDays(date, 3), addDays(date, 40)];
  await api.setTargets({ protein: 180, effectiveFrom: later });
  await openTargets(page);
  const saveFrom = async (day: string, kcal: string) => {
    await fill(page, { Energy: kcal });
    await start(page).selectOption("later");
    await page.getByLabel("Start date").fill(day);
    await saveButton(page).click();
    await expect(page.getByText(`They apply from ${usDate(day)} on.`)).toBeVisible();
    await expect(upcoming(page)).toContainText(new Intl.NumberFormat("en-US").format(Number(kcal)));
    // The form shows today's targets again.
    await expectForm(page, "2200", "150", "240", "70");
    await expect(start(page)).toHaveValue("today");
  };
  await saveFrom(soon, "2100");
  expect((await expectScreenToMatch(page, api)).upcoming).toHaveLength(2);
  await saveFrom(soon, "2150");
  const targets = await expectScreenToMatch(page, api);
  expect(targets.current).toMatchObject({ kcal: 2200 });
  expect(targets.upcoming).toMatchObject([{ effectiveFrom: soon, kcal: 2150 }, { effectiveFrom: later }]);

  apiRequests.length = 0;
  const remove = page.getByRole("button", { name: `Delete From ${usDate(soon)}` });
  await remove.click();
  const dialog = page.getByRole("dialog", { name: `Targets from ${usDate(soon)}` });
  await dialog.getByRole("button", { name: "Keep targets" }).click();
  await expect(dialog).toBeHidden();
  await expect(remove).toBeFocused();
  expect(writes(apiRequests)).toEqual([]);

  await remove.click();
  await dialog.getByRole("button", { name: "Yes, delete" }).dblclick();
  await expect(page.getByText(`The targets from ${usDate(soon)} were deleted.`)).toBeVisible();
  await expect(upcoming(page).getByRole("listitem")).toHaveCount(1);
  await expect(page.getByRole("heading", { name: "Upcoming targets" })).toBeFocused();
  expect(writes(apiRequests)).toHaveLength(1);
  expect((await expectScreenToMatch(page, api)).upcoming).toMatchObject([{ effectiveFrom: later }]);
  // Started targets cannot be deleted.
  await expect(current(page).getByRole("button")).toHaveCount(0);
});

test("removing all needs a confirmation", async ({ page, api, apiRequests }) => {
  await api.setTargets({ protein: 150 });
  const day = addDays((await api.today()).date, 10);
  await openTargets(page);
  await fill(page, { Protein: "" });
  await saveButton(page).click();
  const dialog = page.getByRole("dialog", { name: "Remove all targets?" });
  await expect(dialog).toContainText("no targets from today on");
  await dialog.getByRole("button", { name: "Cancel" }).click();
  await expect(dialog).toBeHidden();
  await expect(saveButton(page)).toBeFocused();
  expect(writes(apiRequests)).toEqual([]);

  await start(page).selectOption("later");
  await page.getByLabel("Start date").fill(day);
  await saveButton(page).click();
  await expect(dialog).toContainText(`no targets from ${usDate(day)} on`);
  await dialog.getByRole("button", { name: "Yes, remove" }).click();
  await expect(page.getByText(`The targets were removed. None apply from ${usDate(day)} on.`)).toBeVisible();
  await expect(upcoming(page).getByRole("listitem")).toHaveCount(1);
  expect((await expectScreenToMatch(page, api)).current).toMatchObject({ protein: 150 });

  await fill(page, { Protein: "" });
  await saveButton(page).click();
  await dialog.getByRole("button", { name: "Yes, remove" }).click();
  await expect(current(page)).toContainText("No targets are set for today.");
  await expect(saveButton(page)).toBeFocused();
  expect((await expectScreenToMatch(page, api)).current).toMatchObject({ protein: null });
  expect(writes(apiRequests)).toHaveLength(2);
  await page.getByRole("link", { name: "Today" }).click();
  await expect(page.getByText("No targets are set.")).toBeVisible();
});

test("both warnings stay visible and say that the targets were saved", async ({ page, api }) => {
  await page.clock.install();
  await openTargets(page);
  await fill(page, { Energy: "1000", Protein: "150", Carbs: "240", Fat: "70" });
  await saveButton(page).click();
  const saved = page.getByRole("status").filter({ hasText: "The targets were saved." });
  await expect(saved).toContainText("The kcal target does not fit the targets for protein, carbs and fat");
  await expect(saved).toContainText("The kcal target is below 1200 kcal per day.");
  await expectScreenToMatch(page, api);

  await fill(page, { Fat: "71" });
  await page.clock.fastForward("00:31");
  const refreshed = page.waitForResponse((response) => response.url().endsWith("/targets/history"));
  await returnToTab(page);
  await refreshed;
  await expect(saved).toContainText("The kcal target is below 1200 kcal per day.");
  // Returning to the tab also keeps what was typed.
  await expectForm(page, "1000", "150", "240", "71");
});

test("a refresh in the background closes no dialog", async ({ page, api }) => {
  const day = addDays((await api.today()).date, 5);
  await api.setTargets({ protein: 150 });
  await api.setTargets({ ...TARGETS, effectiveFrom: day });
  await page.clock.install();
  await openTargets(page);
  const refresh = async () => {
    await page.clock.fastForward("00:31");
    const refreshed = page.waitForResponse((response) => response.url().endsWith("/targets/history"));
    await returnToTab(page);
    await refreshed;
  };
  await page.getByRole("button", { name: "Delete From" }).click();
  // Another client deletes them. The dialog stays, and says so afterwards.
  await api.deleteTargets(day);
  await refresh();
  await expect(page.locator("li")).toHaveCount(0);
  await expect(page.getByRole("dialog", { name: "Targets from" })).toBeVisible();
  await page.getByRole("button", { name: "Keep targets" }).click();
  await expect(page.getByRole("heading", { name: "Upcoming targets" })).toBeFocused();

  await fill(page, { Protein: "" });
  await saveButton(page).click();
  await refresh();
  await expect(page.getByRole("dialog", { name: "Remove all targets?" })).toBeVisible();
  await page.getByRole("button", { name: "Yes, remove" }).click();
  await expect(current(page)).toContainText("No targets are set for today.");
  await expectScreenToMatch(page, api);
});

test("refused values are explained next to their field", async ({ page, api, apiRequests }) => {
  await api.setTargets(TARGETS);
  const { date } = await api.today();
  await openTargets(page);
  const energy = form(page).getByLabel("Energy");
  for (const text of ["2.200", "2,200", "2 200", "+2200"]) {
    await energy.fill(text);
    await saveButton(page).click();
    await expect(energy).toHaveAccessibleDescription(/^Enter only digits/);
    await expect(energy).toBeFocused();
  }
  await energy.fill("2200");
  await start(page).selectOption("later");
  await saveButton(page).click();
  await expect(page.getByLabel("Start date")).toHaveAccessibleDescription("Enter a start date.");
  await expect(page.getByLabel("Start date")).toBeFocused();
  expect(writes(apiRequests)).toEqual([]);

  await fill(page, { Energy: "500", Fat: "0" });
  await page.getByLabel("Start date").fill(addDays(date, -1));
  await saveButton(page).click();
  await expect(energy).toHaveAccessibleDescription(/^Energy must be at least 800/);
  await expect(form(page).getByLabel("Fat")).toHaveAccessibleDescription(/^Fat must be at least 0\.1/);
  await expect(page.getByLabel("Start date")).toHaveAccessibleDescription(/^The start date must be between today/);
  await expect(energy).toBeFocused();
  await expectForm(page, "500", "150", "240", "0");
  expect((await expectScreenToMatch(page, api)).current).toMatchObject(TARGETS);

  // The error of a removal gets the focus too, although a dialog was open.
  await fill(page, { Energy: "", Protein: "", Carbs: "", Fat: "" });
  await saveButton(page).click();
  await page.getByRole("button", { name: "Yes, remove" }).click();
  await expect(page.getByLabel("Start date")).toHaveAccessibleDescription(/^The start date must be between today/);
  await expect(page.getByLabel("Start date")).toBeFocused();
});

test("no connection and an error 500 keep the input, which can be sent again", async ({ page, api, context }) => {
  const day = addDays((await api.today()).date, 5);
  await api.setTargets({ ...TARGETS, effectiveFrom: day });
  await openTargets(page);
  await fill(page, { Protein: "150" });
  await context.setOffline(true);
  await saveButton(page).click();
  await expect(form(page).getByRole("alert")).toContainText("Sammich cannot be reached.");
  await context.setOffline(false);
  await withServerError(async () => {
    await saveButton(page).click();
    await expect(form(page).getByRole("alert")).toContainText("The server has a problem.");
  }, "targets");
  await expectForm(page, "", "150", "", "");
  await saveButton(page).click();
  await expect(current(page)).toContainText("150 g");
  await expectScreenToMatch(page, api);

  await page.getByRole("button", { name: "Delete From" }).click();
  const dialog = page.getByRole("dialog");
  await context.setOffline(true);
  await dialog.getByRole("button", { name: "Yes, delete" }).click();
  await expect(dialog.getByRole("alert")).toContainText("Sammich cannot be reached.");
  await context.setOffline(false);
  await dialog.getByRole("button", { name: "Yes, delete" }).click();
  await expect(upcoming(page)).toContainText("None are planned.");
  await expectScreenToMatch(page, api);
});

test("upcoming targets that no longer exist", async ({ page, api }) => {
  const day = addDays((await api.today()).date, 5);
  await api.setTargets({ ...TARGETS, effectiveFrom: day });
  await openTargets(page);
  await page.getByRole("button", { name: "Delete From" }).click();
  await api.deleteTargets(day);
  await page.getByRole("button", { name: "Yes, delete" }).click();
  await expect(page.getByText(`The targets from ${usDate(day)} were already deleted, or they have started.`)).toBeVisible();
  await expect(upcoming(page)).toContainText("None are planned.");
  await expect(page.getByRole("heading", { name: "Upcoming targets" })).toBeFocused();
});

test("a failed refresh after saving says that the data is old", async ({ page, api, apiRequests }) => {
  await api.setTargets(TARGETS);
  await openTargets(page);
  await withoutRefresh(page, async () => {
    await fill(page, { Protein: "160" });
    await saveButton(page).click();
    await expect(page.getByText("Your change was saved, but you see old data.")).toBeVisible();
    await expect(page.getByText("The targets were saved.")).toBeVisible();
    // The old targets in the form would look as if nothing was saved.
    await expectForm(page, "2200", "160", "240", "70");
    await saveButton(page).click();
    expect(writes(apiRequests)).toHaveLength(1);
  });
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(current(page)).toContainText("160 g");
  await expect(page.getByRole("heading", { name: "Targets", exact: true })).toBeFocused();
  await expectScreenToMatch(page, api);
});

test("a double click, a repeated Enter or no change", async ({ page, api, apiRequests }) => {
  await openTargets(page);
  await saveButton(page).click();
  await expect(page.getByText("Nothing was changed.")).toBeVisible();
  expect(writes(apiRequests)).toEqual([]);

  // Without a delay, so that the second click can come after the answer.
  await fill(page, { Protein: "150" });
  await saveButton(page).dblclick();
  await expect(current(page)).toContainText("150 g");
  await fill(page, { Protein: "160" });
  for (let i = 0; i < 5; i++) {
    await page.keyboard.press("Enter");
  }
  await expect(current(page)).toContainText("160 g");
  await page.waitForTimeout(300);
  expect(writes(apiRequests)).toHaveLength(2);
  await expectScreenToMatch(page, api);
});

test("the login leads back to the targets", async ({ page, api, apiRequests }) => {
  await api.setTargets(TARGETS);
  await page.goto("/targets");
  await submitPassword(page, ownerPassword());
  await expect(page.getByRole("heading", { name: "Targets", exact: true })).toBeFocused();
  await expect(page).toHaveURL(/\/targets$/);

  await fill(page, { Protein: "160" });
  endSessions();
  apiRequests.length = 0;
  await saveButton(page).click();
  await expect(page.getByText("Your session has ended. Log in again to continue.")).toBeVisible();
  await page.waitForTimeout(300);
  expect(apiRequests).toHaveLength(1);
  await submitPassword(page, ownerPassword());
  await expect(page).toHaveURL(/\/targets$/);
  await expectForm(page, "2200", "150", "240", "70");
});

test("a first value is sent again after a change without an answer", async ({ page, api, apiRequests }) => {
  await api.setTargets(TARGETS);
  await openTargets(page);
  await loseAnswer(page);
  await fill(page, { Protein: "160" });
  await saveButton(page).click();
  await expect(form(page).getByRole("alert")).toContainText("Sammich cannot be reached.");
  // The page finds out by itself that it was stored, and the input stays.
  await expect(current(page)).toContainText("160 g");
  await expectForm(page, "2200", "160", "240", "70");
  await expectScreenToMatch(page, api);

  await fill(page, { Protein: "150" });
  await saveButton(page).dblclick();
  await expect(page.getByText("The targets were saved.")).toBeVisible();
  await expect(current(page)).toContainText("150 g");
  expect(writes(apiRequests)).toHaveLength(2);
  expect((await expectScreenToMatch(page, api)).current).toMatchObject(TARGETS);

  // Now everything is up to date again.
  await fill(page, { Protein: "150" });
  await saveButton(page).click();
  await expect(page.getByText("Nothing was changed.")).toBeVisible();
  expect(writes(apiRequests)).toHaveLength(2);
});

test("a first value is sent again also if the targets cannot be loaded", async ({ page, api, apiRequests }) => {
  await api.setTargets(TARGETS);
  await openTargets(page);
  await loseAnswer(page);
  await withoutRefresh(page, async () => {
    await fill(page, { Protein: "160" });
    await saveButton(page).click();
    await expect(page.getByText("You see old data.")).toBeVisible();
    await expectForm(page, "2200", "160", "240", "70");
    await expect(current(page)).toContainText("150 g");
    expect((await api.targets()).current).toMatchObject({ protein: 160 });

    await fill(page, { Protein: "150" });
    await saveButton(page).focus();
    for (let i = 0; i < 4; i++) {
      await page.keyboard.press("Enter");
    }
    await expect(page.getByText("The targets were saved.")).toBeVisible();
    await expect(page.getByText("Your change was saved, but you see old data.")).toBeVisible();
    await expect(page.getByText("Nothing was changed.")).toBeHidden();
    expect((await api.targets()).current).toMatchObject(TARGETS);
    expect(writes(apiRequests)).toHaveLength(2);

    // An attempt without an answer must not look like the one before it.
    await loseAnswer(page);
    await fill(page, { Protein: "170" });
    await saveButton(page).click();
    await expect(page.getByText(/You see old data\./)).toBeVisible();
    await expect(page.getByText("The targets were saved.")).toBeHidden();
  });
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(current(page)).toContainText("170 g");
  await expect(page.getByText("You see old data.")).toBeHidden();
  await expectScreenToMatch(page, api);
});

for (const canLoad of [true, false]) {
  test(`emptied fields remove targets saved without an answer, ${canLoad ? "" : "not "}loaded again`, async ({
    page,
    api,
  }) => {
    await openTargets(page);
    await loseAnswer(page);
    const removeAll = async () => {
      await fill(page, { Energy: "2200", Protein: "150", Carbs: "240", Fat: "70" });
      await saveButton(page).click();
      await expect(form(page).getByRole("alert")).toContainText("Sammich cannot be reached.");
      await expect(canLoad ? current(page).getByText("150 g") : page.getByText("You see old data.")).toBeVisible();
      expect((await api.targets()).current).toMatchObject(TARGETS);

      await fill(page, { Energy: "", Protein: "", Carbs: "", Fat: "" });
      await saveButton(page).click();
      const dialog = page.getByRole("dialog", { name: "Remove all targets?" });
      await expect(dialog).toContainText("no targets from today on");
      await dialog.getByRole("button", { name: "Yes, remove" }).click();
      await expect(page.getByText("The targets were removed.")).toBeVisible();
    };
    if (canLoad) {
      await removeAll();
    } else {
      await withoutRefresh(page, removeAll);
      await page.getByRole("button", { name: "Try again" }).click();
      await expect(page.getByText("you see old data.")).toBeHidden();
    }
    const targets = await expectScreenToMatch(page, api);
    expect(targets.current).toMatchObject({ kcal: null, protein: null, carbs: null, fat: null });
  });
}

test("after a deletion without an answer, closing the dialog loads the list", async ({ page, api }) => {
  const { date } = await api.today();
  const [soon, later] = [addDays(date, 3), addDays(date, 40)];
  await api.setTargets({ ...TARGETS, effectiveFrom: soon });
  await api.setTargets({ protein: 180, effectiveFrom: later });
  await openTargets(page);
  const deleteWithoutAnswer = async (day: string) => {
    await loseAnswer(page);
    await page.getByRole("button", { name: `Delete From ${usDate(day)}` }).click();
    await page.getByRole("button", { name: "Yes, delete" }).click();
    await expect(page.getByRole("dialog").getByText("Sammich cannot be reached.")).toBeVisible();
    await page.getByRole("button", { name: "Keep targets" }).click();
  };
  await deleteWithoutAnswer(soon);
  await expect(upcoming(page).getByRole("listitem")).toHaveCount(1);
  await expect(page.getByRole("heading", { name: "Upcoming targets" })).toBeFocused();
  expect((await expectScreenToMatch(page, api)).upcoming).toMatchObject([{ effectiveFrom: later }]);

  await withoutRefresh(page, async () => {
    await deleteWithoutAnswer(later);
    await expect(page.getByText("You see old data.")).toBeVisible();
    await expect(upcoming(page).getByRole("listitem")).toHaveCount(1);
  });
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(upcoming(page)).toContainText("None are planned.");
  await expectScreenToMatch(page, api);
});

test("a session that ended with a lost answer causes a single 401", async ({ page, api, apiRequests }) => {
  await api.setTargets(TARGETS);
  await openTargets(page);
  const refused: number[] = [];
  page.on("response", (response) => response.status() === 401 && refused.push(response.status()));
  await page.route(/\/api\/v1\/targets$/, async (route) => {
    await route.fetch();
    endSessions();
    await route.abort();
  });
  await fill(page, { Protein: "160" });
  apiRequests.length = 0;
  await saveButton(page).click();
  await expect(page.getByText("Your session has ended. Log in again to continue.")).toBeVisible();
  await page.waitForTimeout(300);
  expect(refused).toHaveLength(1);
  expect(apiRequests).toHaveLength(2);
});
