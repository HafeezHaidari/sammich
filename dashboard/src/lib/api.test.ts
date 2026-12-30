import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  type ApiError,
  createToken,
  decideConnection,
  deleteEntry,
  editEntry,
  loadToday,
  logIn,
  logOut,
  saveTargets,
} from "./api";

const fetchMock = vi.fn<typeof fetch>();

beforeEach(() => vi.stubGlobal("fetch", fetchMock));
afterEach(() => {
  fetchMock.mockReset();
  vi.unstubAllGlobals();
  vi.useRealTimers();
});

async function failure(promise: Promise<unknown>): Promise<ApiError> {
  return promise.then(
    () => expect.fail("The request should fail"),
    (error) => error,
  );
}

describe("errors", () => {
  it.each([
    [401, "unauthorized"],
    [403, "forbidden"],
    [404, "server"],
    [429, "rateLimited"],
    [500, "server"],
    [502, "server"],
  ])("status %i is %s", async (status, kind) => {
    fetchMock.mockResolvedValue(new Response("<p>Example</p>", { status }));
    expect(await failure(logOut())).toMatchObject({ name: "ApiError", kind, status, retryAt: null });
  });

  it("a blocked address knows when it may try again", async () => {
    vi.useFakeTimers({ now: 1_000_000 });
    fetchMock.mockResolvedValue(new Response(null, { status: 429, headers: { "Retry-After": "90" } }));
    expect(await failure(logIn("example"))).toMatchObject({ kind: "rateLimited", retryAt: 1_090_000 });
  });

  it("refused values name their fields", async () => {
    const errors = [{ field: "amount", message: "must be at most 10000 g or ml" }];
    fetchMock.mockResolvedValue(Response.json({ code: "VALIDATION_FAILED", errors }, { status: 400 }));
    expect(await failure(editEntry("example", { amount: 20000 }))).toMatchObject({ kind: "invalid", status: 400, errors });
  });

  it("only Sammich itself can say that something does not exist", async () => {
    fetchMock.mockResolvedValue(Response.json({ code: "NOT_FOUND" }, { status: 404 }));
    expect(await failure(deleteEntry("example"))).toMatchObject({ kind: "notFound", status: 404 });
    for (const body of ["", "null", "{}", "<p>Example</p>"]) {
      fetchMock.mockResolvedValue(new Response(body, { status: 404 }));
      expect(await failure(deleteEntry("example"))).toMatchObject({ kind: "server", status: 404 });
    }
  });

  it("no connection is unreachable", async () => {
    fetchMock.mockRejectedValue(new TypeError("Failed to fetch"));
    expect(await failure(logOut())).toMatchObject({ kind: "unreachable", status: null });
  });

  it("an answer that takes too long is unreachable", async () => {
    vi.spyOn(AbortSignal, "timeout").mockReturnValue(AbortSignal.abort(new DOMException("", "TimeoutError")));
    fetchMock.mockImplementation(async (_, init) => {
      init?.signal?.throwIfAborted();
      return new Response();
    });
    expect(await failure(logOut())).toMatchObject({ kind: "unreachable" });
    vi.restoreAllMocks();
  });

  it("a page instead of JSON is a problem of the server", async () => {
    fetchMock.mockResolvedValue(new Response("<p>Welcome to the hotel</p>"));
    expect(await failure(loadToday(new AbortController().signal))).toMatchObject({ kind: "server" });
  });
});

describe("requests", () => {
  it("send the header that protects the session, and the password only in the body", async () => {
    fetchMock.mockResolvedValue(new Response("{}"));
    await logIn("example password");
    const [url, init] = fetchMock.mock.calls[0]!;
    expect(url).toBe("/api/v1/auth/login");
    expect(init).toMatchObject({ method: "POST", body: '{"password":"example password"}' });
    expect(init?.headers).toMatchObject({ "X-Requested-With": "sammich" });
  });

  it("change only what they contain", async () => {
    fetchMock.mockImplementation(async () => new Response("{}"));
    await editEntry("example", { amount: 200 });
    await saveTargets({ kcal: null, protein: 150, carbs: null, fat: null });
    expect(fetchMock.mock.calls.map(([url, init]) => [init?.method, url, init?.body])).toEqual([
      ["PATCH", "/api/v1/entries/example", '{"amount":200}'],
      ["PUT", "/api/v1/targets", '{"kcal":null,"protein":150,"carbs":null,"fat":null}'],
    ]);
  });

  it("load the day the server calls today", async () => {
    fetchMock.mockResolvedValueOnce(new Response('{"date": "2026-12-29"}'));
    fetchMock.mockResolvedValueOnce(new Response('{"date": "2026-12-29", "entries": []}'));
    expect(await loadToday(new AbortController().signal)).toEqual({ date: "2026-12-29", entries: [] });
    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(["/api/v1/summary/today", "/api/v1/days/2026-12-29"]);
  });

  it("stop after the first 401", async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 401 }));
    expect(await failure(loadToday(new AbortController().signal))).toMatchObject({ kind: "unauthorized" });
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it("send a decision once", async () => {
    fetchMock.mockRejectedValue(new TypeError("Failed to fetch"));
    expect(await failure(decideConnection("example", false))).toMatchObject({ kind: "unreachable" });
    expect(fetchMock.mock.calls.map(([url, init]) => [init?.method, url, init?.body])).toEqual([
      ["POST", "/api/v1/connections/example", '{"allow":false}'],
    ]);
  });

  it("create a token once and leave its value out of the address", async () => {
    fetchMock.mockRejectedValue(new TypeError("Failed to fetch"));
    expect(await failure(createToken("WIDGET", "example"))).toMatchObject({ kind: "unreachable" });
    expect(fetchMock.mock.calls.map(([url, init]) => [init?.method, url, init?.body])).toEqual([
      ["POST", "/api/v1/tokens", '{"kind":"WIDGET","label":"example"}'],
    ]);
  });
});
