/** The only module that sends requests. Types follow "Shared JSON" in docs/ARCHITECTURE.md. */

export interface Progress {
  consumed: number;
  target: number | null;
  remaining: number | null;
  percent: number | null;
}

export interface Entry {
  id: string;
  productId: string | null;
  name: string;
  estimated: boolean;
  amount: number | null;
  basis: "G" | "ML" | null;
  kcal: number;
  protein: number;
  carbs: number;
  fat: number;
  eatenAt: string;
}

export interface DaySummary {
  date: string;
  timezone: string;
  updatedAt: string;
  kcal: Progress;
  protein: Progress;
  carbs: Progress;
  fat: Progress;
  targetsSet: boolean;
  entryCount: number;
  estimatedCount: number;
}

export interface Day extends DaySummary {
  entries: Entry[];
}

export type ErrorKind = "unauthorized" | "forbidden" | "rateLimited" | "server" | "unreachable";

export class ApiError extends Error {
  constructor(
    readonly kind: ErrorKind,
    readonly status: number | null = null,
    /** When a blocked address may try again, in milliseconds since 1970. */
    readonly retryAt: number | null = null,
  ) {
    super(kind);
    this.name = "ApiError";
  }
}

export const TIMEOUT_MS = 15_000;

/** Every failure is an ApiError, except when the caller aborts the request. */
async function request<T>(method: string, path: string, body?: unknown, signal?: AbortSignal): Promise<T> {
  const timeout = AbortSignal.timeout(TIMEOUT_MS);
  try {
    const response = await fetch(`/api/v1${path}`, {
      method,
      cache: "no-store",
      headers: {
        Accept: "application/json",
        "X-Requested-With": "sammich",
        ...(body === undefined ? {} : { "Content-Type": "application/json" }),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: signal ? AbortSignal.any([signal, timeout]) : timeout,
    });
    if (!response.ok) {
      throw errorOf(response);
    }
    return (response.status === 204 ? undefined : await response.json()) as T;
  } catch (error) {
    signal?.throwIfAborted();
    if (error instanceof ApiError) {
      throw error;
    }
    // Not JSON: something between the browser and Sammich answered.
    throw new ApiError(error instanceof SyntaxError ? "server" : "unreachable");
  }
}

function errorOf(response: Response): ApiError {
  switch (response.status) {
    case 401:
      return new ApiError("unauthorized", 401);
    case 403:
      return new ApiError("forbidden", 403);
    case 429: {
      const seconds = Number.parseInt(response.headers.get("Retry-After") ?? "", 10);
      return new ApiError("rateLimited", 429, Number.isNaN(seconds) ? null : Date.now() + seconds * 1000);
    }
    default:
      return new ApiError("server", response.status);
  }
}

export async function logIn(password: string): Promise<void> {
  await request("POST", "/auth/login", { password });
}

export async function logOut(): Promise<void> {
  await request("POST", "/auth/logout");
}

/**
 * The entries need the date, and only the server knows which day it is in its timezone. The requests run one
 * after the other, so an ended session causes a single failed one.
 */
export async function loadToday(signal: AbortSignal): Promise<Day> {
  const { date } = await request<DaySummary>("GET", "/summary/today", undefined, signal);
  return request<Day>("GET", `/days/${date}`, undefined, signal);
}
