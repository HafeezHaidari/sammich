import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { type Day, type DaySummary, loadDay, loadDays, loadSummary } from "./api";
import { dayHref, historyAddress, loadHistoryDay, loadWeek, weekHref, withNewToday } from "./history";

vi.mock("./api", async (original) => ({
  ...(await original<typeof import("./api")>()),
  loadSummary: vi.fn(),
  loadDays: vi.fn(),
  loadDay: vi.fn(),
}));

const summary = (date: string, updatedAt = "2026-12-30T18:00:00Z") =>
  ({ date, timezone: "Europe/Berlin", updatedAt }) as DaySummary;
const { signal } = new AbortController();

beforeEach(() => {
  vi.mocked(loadSummary).mockResolvedValue(summary("2026-12-30"));
  vi.mocked(loadDays).mockImplementation(async (from, to) => [summary(from), summary(to, "2026-12-30T18:00:01Z")]);
  vi.mocked(loadDay).mockImplementation(async (date) => ({ ...summary(date, "2026-12-30T18:00:01Z"), entries: [] }) as unknown as Day);
});
afterEach(() => {
  vi.clearAllMocks();
  vi.useRealTimers();
});

describe("historyAddress", () => {
  it.each([
    ["", { show: "week", day: null }],
    ["?", { show: "week", day: null }],
    ["?week=2026-12-21", { show: "week", day: "2026-12-21" }],
    ["?week=2026-12-24", { show: "week", day: "2026-12-24" }],
    ["?date=2024-02-29", { show: "day", day: "2024-02-29" }],
    ["?date=2026%2D12%2D28", { show: "day", day: "2026-12-28" }],
  ])("reads %j", (search, address) => expect(historyAddress(search)).toEqual(address));

  it.each([
    ...["?week=", "?week", "?date=", "?date=2026-02-30", "?week=1999-12-27", "?date=2100-01-01"],
    ...["?week=2026-12-21&week=2026-12-21", "?date=2026-12-28&date=2026-12-29", "?week=2026-12-21&date=2026-12-28"],
    ...["?date=2026-12-28&other=1", "?other=2026-12-28", "?Date=2026-12-28", "?2026-12-28"],
    ...["?date=../tokens/0b8f7c52", "?date=..%2Ftokens%2F0b8f7c52", "?week=2026-12-21%26to=2026-12-31", "?date=2026-12-28/.."],
  ])("refuses %j", (search) => expect(historyAddress(search)).toBeNull());
});

describe("links", () => {
  it("lead to a valid address also in the first week", () => {
    expect(weekHref("2026-12-21")).toBe("/history?week=2026-12-21");
    expect(weekHref("1999-12-27")).toBe("/history?week=2000-01-01");
  });

  it("lead to the today screen for today", () => {
    expect(dayHref("2026-12-30", "2026-12-30")).toBe("/");
    expect(dayHref("2026-12-29", "2026-12-30")).toBe("/history?date=2026-12-29");
  });
});

describe("loadWeek", () => {
  it.each([
    ["the current week until today", null, "2026-12-28", ["2026-12-28", "2026-12-30"]],
    ["the week with this day", "2026-12-24", "2026-12-21", ["2026-12-21", "2026-12-27"]],
    ["the current week by its day", "2026-12-31", "2026-12-28", ["2026-12-28", "2026-12-30"]],
    ["the first week without days the API refuses", "2000-01-02", "1999-12-27", ["2000-01-01", "2000-01-02"]],
  ])("loads %s", async (_, day, monday, range) => {
    expect(await loadWeek(day, signal)).toMatchObject({ today: "2026-12-30", monday, updatedAt: "2026-12-30T18:00:01Z" });
    expect(vi.mocked(loadDays).mock.calls).toEqual([[...range, signal]]);
  });

  it("loads no days of a week that has not started", async () => {
    expect(await loadWeek("2027-01-04", signal)).toMatchObject({ monday: "2027-01-04", days: [], today: "2026-12-30" });
    expect(loadDays).not.toHaveBeenCalled();
  });

  it("sends nothing else after the first request has failed", async () => {
    vi.mocked(loadSummary).mockRejectedValue(new Error("example"));
    await expect(loadWeek(null, signal)).rejects.toThrow("example");
    await expect(loadHistoryDay("2026-12-28", signal)).rejects.toThrow("example");
    expect(loadDays).not.toHaveBeenCalled();
    expect(loadDay).not.toHaveBeenCalled();
  });
});

it("loadHistoryDay has the day and what the server calls today", async () => {
  expect(await loadHistoryDay("2026-12-28", signal)).toMatchObject({ today: "2026-12-30", day: { date: "2026-12-28" } });
});

it("withNewToday changes only today, and only after midnight of the server", () => {
  const arrivedAt = Date.parse("2020-05-05T05:05:05Z");
  const data = { today: "2026-12-30", timezone: "Europe/Berlin", updatedAt: "2026-12-30T22:00:00Z", monday: "2026-12-28" };
  vi.useFakeTimers({ now: arrivedAt + 60 * 60 * 1000 - 1 });
  expect(withNewToday(data, arrivedAt)).toBe(data);
  vi.setSystemTime(arrivedAt + 60 * 60 * 1000);
  const next = withNewToday(data, arrivedAt);
  expect(next).toEqual({ ...data, today: "2026-12-31" });
  expect(withNewToday(next, arrivedAt)).toBe(next);
});
