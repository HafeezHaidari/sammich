import { act, cleanup, renderHook } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError, type Day, loadToday } from "./api";
import { REFRESH_INTERVAL_MS, useToday } from "./useToday";

vi.mock("./api", async (original) => ({ ...(await original<typeof import("./api")>()), loadToday: vi.fn() }));

const load = vi.mocked(loadToday);
const EVENING = Date.parse("2026-12-29T18:42:00Z");

/** As the server would answer now. */
function dayNow(clockError = 0): Day {
  const updatedAt = new Date(Date.now() - clockError).toISOString();
  const none = { consumed: 0, target: null, remaining: null, percent: null };
  return {
    date: updatedAt.slice(0, 10),
    timezone: "UTC",
    updatedAt,
    kcal: none,
    protein: none,
    carbs: none,
    fat: none,
    targetsSet: false,
    entryCount: 0,
    estimatedCount: 0,
    entries: [],
  };
}

function setVisible(visible: boolean) {
  vi.spyOn(document, "visibilityState", "get").mockReturnValue(visible ? "visible" : "hidden");
  document.dispatchEvent(new Event("visibilitychange"));
}

async function returnToTab() {
  await act(async () => {
    setVisible(false);
    setVisible(true);
  });
}

const advance = (milliseconds: number) => act(() => vi.advanceTimersByTimeAsync(milliseconds));

async function start(onUnauthorized = vi.fn()) {
  const { result, unmount } = renderHook(() => useToday(onUnauthorized));
  await advance(0);
  return { result, unmount, onUnauthorized };
}

beforeEach(() => {
  vi.useFakeTimers({ now: EVENING });
  load.mockImplementation(async () => dayNow());
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  load.mockReset();
  vi.useRealTimers();
});

describe("returning to the tab", () => {
  it("refreshes at most once every 30 seconds", async () => {
    const { result } = await start();
    expect(load).toHaveBeenCalledTimes(1);

    await advance(REFRESH_INTERVAL_MS - 1);
    await returnToTab();
    expect(load).toHaveBeenCalledTimes(1);

    await advance(1);
    await returnToTab();
    await returnToTab();
    expect(load).toHaveBeenCalledTimes(2);
    expect(result.current.day?.updatedAt).toBe("2026-12-29T18:42:30.000Z");
  });

  it("does not refresh while the tab is only open", async () => {
    await start();
    await advance(60 * 60 * 1000);
    expect(load).toHaveBeenCalledTimes(1);
  });
});

describe("failed refresh", () => {
  it("keeps the day and its time", async () => {
    const { result } = await start();
    const day = result.current.day;
    load.mockRejectedValueOnce(new ApiError("unreachable"));
    await act(async () => result.current.refresh());

    expect(result.current).toMatchObject({ day, loading: false, error: { kind: "unreachable" } });

    await act(async () => result.current.refresh());
    expect(result.current.error).toBeNull();
  });

  it("stops everything after a 401", async () => {
    const { result, onUnauthorized } = await start();
    load.mockRejectedValue(new ApiError("unauthorized", 401));
    await act(async () => result.current.refresh());
    await advance(REFRESH_INTERVAL_MS);
    await returnToTab();
    await act(async () => result.current.refresh());

    expect(load).toHaveBeenCalledTimes(2);
    expect(onUnauthorized).toHaveBeenCalledExactlyOnceWith(true);
  });
});

describe("another day", () => {
  const untilMidnight = Date.parse("2026-12-30T00:00:00Z") - EVENING;

  it("is loaded after midnight", async () => {
    const { result } = await start();
    await advance(untilMidnight - 1);
    expect(load).toHaveBeenCalledTimes(1);
    await advance(10_000);
    expect(load).toHaveBeenCalledTimes(2);
    expect(result.current.day?.date).toBe("2026-12-30");
  });

  it("removes yesterday's data even if loading fails", async () => {
    const { result } = await start();
    load.mockRejectedValue(new ApiError("unreachable"));
    await advance(untilMidnight + 10_000);

    expect(result.current).toMatchObject({ day: null, error: { kind: "unreachable" } });
    await advance(60_000);
    expect(load).toHaveBeenCalledTimes(2);
  });

  it("removes yesterday's data when the tab was hidden over midnight", async () => {
    const { result } = await start();
    await act(async () => setVisible(false));
    await advance(untilMidnight + 60_000);
    expect(load).toHaveBeenCalledTimes(1);

    load.mockReturnValue(new Promise(() => {}));
    await act(async () => setVisible(true));
    expect(load).toHaveBeenCalledTimes(2);
    expect(result.current).toMatchObject({ day: null, loading: true });
  });

  it("does not depend on the clock of the device", async () => {
    const twoDays = 2 * 24 * 60 * 60 * 1000;
    load.mockImplementation(async () => dayNow(twoDays));
    const { result } = await start();
    await advance(60_000);
    expect(load).toHaveBeenCalledTimes(1);
    expect(result.current.day?.date).toBe("2026-12-27");
  });
});

describe("pause", () => {
  it("aborts the running request and sends no other", async () => {
    load.mockReturnValue(new Promise(() => {}));
    const { result } = await start();
    act(() => result.current.pause());
    expect(load.mock.calls[0]![0].aborted).toBe(true);
    await act(async () => result.current.refresh());
    expect(load).toHaveBeenCalledTimes(1);

    load.mockImplementation(async () => dayNow());
    await act(async () => result.current.resume());
    expect(result.current).toMatchObject({ loading: false, error: null });
    expect(result.current.day).not.toBeNull();
  });

  it("resumes without a request if none was interrupted", async () => {
    const { result } = await start();
    act(() => result.current.pause());
    await act(async () => result.current.resume());
    expect(load).toHaveBeenCalledTimes(1);
    await act(async () => result.current.refresh());
    expect(load).toHaveBeenCalledTimes(2);
  });

  it("happens when the screen is left", async () => {
    load.mockReturnValue(new Promise(() => {}));
    const { unmount } = await start();
    unmount();
    expect(load.mock.calls[0]![0].aborted).toBe(true);
  });
});
