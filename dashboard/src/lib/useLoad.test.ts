import { act, cleanup, renderHook } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "./api";
import { REFRESH_INTERVAL_MS, type Store, useLoad } from "./useLoad";

const load = vi.fn<(signal: AbortSignal) => Promise<string>>();
const onUnauthorized = vi.fn();

/** What the browser does when it keeps the page in memory, or when it does not. */
const leave = (persisted = true) => act(async () => dispatchEvent(new PageTransitionEvent("pagehide", { persisted })));
const comeBack = (persisted = true) => act(async () => dispatchEvent(new PageTransitionEvent("pageshow", { persisted })));

async function start() {
  const { result } = renderHook(() => useLoad(load, onUnauthorized));
  await act(async () => {});
  return result;
}

/** Lets the test decide when a request is answered. */
function held<T>() {
  let resolve!: (value: T) => void;
  let reject!: (error: unknown) => void;
  const promise = new Promise<T>((onResolve, onReject) => {
    resolve = onResolve;
    reject = onReject;
  });
  return { promise, resolve, reject };
}

beforeEach(() => {
  let count = 0;
  load.mockImplementation(async () => `answer ${++count}`);
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
  load.mockReset();
  onUnauthorized.mockReset();
});

describe("going back to a page that the browser has kept", () => {
  it("loads the data again, and only then", async () => {
    const result = await start();
    await leave(false);
    await comeBack(false);
    expect(load).toHaveBeenCalledTimes(1);

    await leave();
    expect(load).toHaveBeenCalledTimes(1);
    await comeBack();
    expect(load).toHaveBeenCalledTimes(2);
    expect(result.current).toMatchObject({ data: "answer 2", loading: false, error: null });
  });

  it("ignores the answer to a request from before", async () => {
    const early = held<string>();
    load.mockReturnValueOnce(early.promise);
    const result = await start();
    await leave();
    expect(load.mock.calls[0]![0].aborted).toBe(true);
    await comeBack();
    await act(async () => early.resolve("old answer"));
    expect(load).toHaveBeenCalledTimes(2);
    expect(result.current).toMatchObject({ data: "answer 1", loading: false });
  });

  it("sends a single request if the tab becomes visible at the same time", async () => {
    vi.useFakeTimers();
    await start();
    await leave();
    vi.setSystemTime(Date.now() + REFRESH_INTERVAL_MS);
    load.mockReturnValue(new Promise(() => {}));
    await act(async () => document.dispatchEvent(new Event("visibilitychange")));
    await comeBack();
    expect(load).toHaveBeenCalledTimes(2);
  });

  it("sends nothing while a change is running, and loads the data after it", async () => {
    const result = await start();
    const change = held<void>();
    let sent!: Promise<unknown>;
    await act(async () => {
      sent = result.current.change(() => change.promise).catch((error) => error);
    });
    await leave();
    await comeBack();
    expect(load).toHaveBeenCalledTimes(1);

    await act(async () => change.reject(new ApiError("unreachable")));
    expect(await sent).toMatchObject({ kind: "unreachable" });
    expect(load).toHaveBeenCalledTimes(2);
    expect(result.current).toMatchObject({ data: "answer 2", isUpToDate: true });
  });

  it("sends nothing after a 401, or while the page has stopped all requests", async () => {
    const result = await start();
    act(() => result.current.pause());
    await leave();
    await comeBack();
    expect(load).toHaveBeenCalledTimes(1);

    load.mockRejectedValueOnce(new ApiError("unauthorized", 401));
    await act(async () => result.current.resume());
    await leave();
    await comeBack();
    expect(load).toHaveBeenCalledTimes(2);
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
  });
});

describe("a connection that comes back", () => {
  const goOnline = () => act(async () => window.dispatchEvent(new Event("online")));

  it("loads the data again and removes the error", async () => {
    load.mockRejectedValueOnce(new ApiError("unreachable"));
    const result = await start();
    expect(result.current).toMatchObject({ data: null, error: { kind: "unreachable" } });
    await goOnline();
    expect(load).toHaveBeenCalledTimes(2);
    expect(result.current).toMatchObject({ data: "answer 1", error: null });
  });

  it("does not wait for a request from before", async () => {
    load.mockReturnValueOnce(new Promise(() => {}));
    const result = await start();
    await goOnline();
    expect(load.mock.calls[0]![0].aborted).toBe(true);
    expect(result.current).toMatchObject({ data: "answer 1", loading: false });
  });

  it("sends nothing after a 401", async () => {
    load.mockRejectedValueOnce(new ApiError("unauthorized", 401));
    await start();
    await goOnline();
    expect(load).toHaveBeenCalledTimes(1);
  });
});

describe("a store", () => {
  const read = vi.fn<Store<string>["read"]>();
  const store = { read, write: vi.fn<Store<string>["write"]>() };
  async function startWithStore() {
    const { result } = renderHook(() => useLoad(load, onUnauthorized, undefined, store));
    await act(async () => {});
    return result;
  }
  beforeEach(() => {
    read.mockReset().mockReturnValue({ data: "stored", arrivedAt: 7 });
    store.write.mockReset();
  });

  it("gets every answer, and is not read when loading works", async () => {
    const result = await startWithStore();
    expect(store.write.mock.calls).toEqual([["answer 1", expect.any(Number)]]);
    expect(read).not.toHaveBeenCalled();
    load.mockRejectedValueOnce(new ApiError("unreachable"));
    await act(async () => result.current.refresh());
    expect(result.current.data).toBe("answer 1");
    expect(read).not.toHaveBeenCalled();
  });

  it.each([new ApiError("unreachable"), new ApiError("server", 502)])("is shown as old after %s", async (error) => {
    load.mockRejectedValueOnce(error);
    const result = await startWithStore();
    expect(result.current).toMatchObject({ data: "stored", error, loading: false, isUpToDate: false });
    expect(store.write).not.toHaveBeenCalled();
    await act(async () => result.current.refresh());
    expect(result.current).toMatchObject({ data: "answer 1", error: null, isUpToDate: true });
  });

  it.each([new ApiError("rateLimited", 429), new ApiError("forbidden", 403), new ApiError("unauthorized", 401)])(
    "is not shown after %s",
    async (error) => {
      load.mockRejectedValueOnce(error);
      expect((await startWithStore()).current.data).toBeNull();
      expect(read).not.toHaveBeenCalled();
    },
  );
});
