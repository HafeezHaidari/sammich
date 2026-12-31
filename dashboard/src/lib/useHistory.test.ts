import { act, cleanup, renderHook } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { ApiError, type Day, type DaySummary, loadDay, loadDays, loadSummary } from "./api";
import { useHistoryDay, useWeek } from "./useHistory";

vi.mock("./api", async (original) => ({
  ...(await original<typeof import("./api")>()),
  loadSummary: vi.fn(),
  loadDays: vi.fn(),
  loadDay: vi.fn(),
}));

// Must stay the same between renders.
const onUnauthorized = vi.fn();
const EVENING = Date.parse("2026-12-29T18:42:00Z");
const UNTIL_MIDNIGHT = Date.parse("2026-12-30T00:00:00Z") - EVENING;

const summary = (date: string) => ({ date, timezone: "UTC", updatedAt: new Date().toISOString() }) as DaySummary;
const advance = (milliseconds: number) => act(() => vi.advanceTimersByTimeAsync(milliseconds));

beforeEach(() => {
  vi.useFakeTimers({ now: EVENING });
  vi.mocked(loadSummary).mockImplementation(async () => summary(new Date().toISOString().slice(0, 10)));
  vi.mocked(loadDays).mockImplementation(async (from, to) => [summary(from), summary(to)]);
  vi.mocked(loadDay).mockImplementation(async (date) => ({ ...summary(date), entries: [] }) as unknown as Day);
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
  vi.useRealTimers();
});

it("keeps an earlier day at midnight, also if loading fails, but not what is today", async () => {
  const { result } = renderHook(() => useHistoryDay("2026-12-28", onUnauthorized));
  await advance(0);
  expect(result.current).toMatchObject({ day: { date: "2026-12-28" }, today: "2026-12-29" });

  vi.mocked(loadSummary).mockRejectedValue(new ApiError("unreachable"));
  await advance(UNTIL_MIDNIGHT + 60_000);
  expect(result.current).toMatchObject({
    day: { date: "2026-12-28" },
    today: "2026-12-30",
    error: { kind: "unreachable" },
  });
  // Midnight causes one request and not one every few seconds.
  expect(loadSummary).toHaveBeenCalledTimes(2);
});

it("loads the current week again at midnight", async () => {
  const { result } = renderHook(() => useWeek(null, onUnauthorized));
  await advance(0);
  expect(result.current.data).toMatchObject({ today: "2026-12-29", monday: "2026-12-28" });
  await advance(UNTIL_MIDNIGHT + 10_000);
  expect(result.current.data).toMatchObject({ today: "2026-12-30" });
  expect(vi.mocked(loadDays).mock.calls.map(([from, to]) => [from, to])).toEqual([
    ["2026-12-28", "2026-12-29"],
    ["2026-12-28", "2026-12-30"],
  ]);
});

it("loads again if going back shows the page as it was left", async () => {
  renderHook(() => useWeek("2026-12-21", onUnauthorized));
  await advance(0);
  const show = (persisted: boolean) =>
    act(async () => window.dispatchEvent(Object.assign(new Event("pageshow"), { persisted })));
  await show(false);
  expect(loadSummary).toHaveBeenCalledTimes(1);
  await show(true);
  expect(loadSummary).toHaveBeenCalledTimes(2);
});
