/** The only module that sends requests. Types follow "Shared JSON" in docs/ARCHITECTURE.md. */

import { removeStoredDay } from "./storedDay";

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

/** Only the fields to change. All values of an estimate are replaced together. */
export interface EntryChanges {
  amount?: number;
  /** Without an offset, so the server reads it in its timezone. */
  eatenAt?: string;
  estimate?: { description: string; kcal: number; protein: number; carbs: number; fat: number };
}

/** An entry that was changed, and the day it belongs to now. */
export interface EditResult {
  entry: Entry;
  day: DaySummary;
}

/** Null means no target. */
export interface TargetValues {
  kcal: number | null;
  protein: number | null;
  carbs: number | null;
  fat: number | null;
}

export interface Targets extends TargetValues {
  effectiveFrom: string;
}

export interface TargetHistory {
  /** Null if there were never any. All values are null after they were removed. */
  current: Targets | null;
  /** The next start date first. */
  upcoming: Targets[];
}

export interface SavedTargets {
  targets: Targets;
  warnings: { code: string; message: string }[];
}

/** Kinds of tokens that can be created. A session comes only from logging in. */
export type ClientKind = "WIDGET" | "SHORTCUT" | "ASSISTANT";

/** A token or session, always without its value. */
export interface AccessToken {
  id: string;
  kind: ClientKind | "SESSION";
  label: string;
  createdAt: string;
  lastUsedAt: string | null;
  expiresAt: string | null;
}

export interface CreatedToken {
  /** The value. The server never sends it again. Never store, log or send it. */
  token: string;
  accessToken: AccessToken;
}

/** What an app asks for, until the owner has decided. */
export interface ConnectionRequest {
  id: string;
  /** Chosen by the app and not proven. */
  name: string | null;
  /** Where the access goes to. */
  host: string;
  /** Whether that is a program on this device. */
  thisDevice: boolean;
  scope: string;
  expiresAt: string;
}

export type ErrorKind =
  | "unauthorized"
  | "forbidden"
  | "rateLimited"
  | "server"
  | "unreachable"
  /** The server refused the values, see "errors". */
  | "invalid"
  | "notFound";

export interface InvalidField {
  /** Null for rules about several fields. */
  field: string | null;
  message: string;
}

export class ApiError extends Error {
  constructor(
    readonly kind: ErrorKind,
    readonly status: number | null = null,
    /** When a blocked address may try again, in milliseconds since 1970. */
    readonly retryAt: number | null = null,
    /** What the server refused, for "invalid". */
    readonly errors: InvalidField[] = [],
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
      throw await errorOf(response);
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

async function errorOf(response: Response): Promise<ApiError> {
  switch (response.status) {
    case 400:
    case 404: {
      // Only Sammich's own answers have a code. A proxy in front of it also answers with 404.
      const { code, errors } = await problemOf(response);
      if (code === "VALIDATION_FAILED") {
        return new ApiError("invalid", response.status, null, errors);
      }
      return new ApiError(code === "NOT_FOUND" ? "notFound" : "server", response.status);
    }
    case 401:
      // Here and not in the pages, so that it is gone before any of them shows the login.
      removeStoredDay();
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

async function problemOf(response: Response): Promise<{ code?: string; errors?: InvalidField[] }> {
  try {
    return ((await response.json()) as { code?: string; errors?: InvalidField[] } | null) ?? {};
  } catch (error) {
    if (error instanceof SyntaxError) {
      return {};
    }
    throw error;
  }
}

export async function logIn(password: string): Promise<void> {
  await request("POST", "/auth/login", { password });
}

export async function logOut(): Promise<void> {
  await request("POST", "/auth/logout");
  removeStoredDay();
}

/**
 * The entries need the date, and only the server knows which day it is in its timezone. The requests run one
 * after the other, so an ended session causes a single failed one.
 */
export async function loadToday(signal: AbortSignal): Promise<Day> {
  const { date } = await loadSummary(signal);
  return loadDay(date, signal);
}

/** Its date is the day the server calls today. */
export function loadSummary(signal: AbortSignal): Promise<DaySummary> {
  return request("GET", "/summary/today", undefined, signal);
}

export function loadDay(date: string, signal: AbortSignal): Promise<Day> {
  return request("GET", `/days/${date}`, undefined, signal);
}

/** Both days are included. The oldest first, also those without entries. */
export async function loadDays(from: string, to: string, signal: AbortSignal): Promise<DaySummary[]> {
  return (await request<{ days: DaySummary[] }>("GET", `/days?from=${from}&to=${to}`, undefined, signal)).days;
}

export function editEntry(id: string, changes: EntryChanges): Promise<EditResult> {
  return request("PATCH", `/entries/${id}`, changes);
}

export async function deleteEntry(id: string): Promise<void> {
  await request("DELETE", `/entries/${id}`);
}

/** One request, so that current and upcoming targets always fit together. */
export function loadTargets(signal: AbortSignal): Promise<TargetHistory> {
  return request("GET", "/targets/history", undefined, signal);
}

/** Replaces all four. Without a start date, they apply from the day the server calls today. */
export function saveTargets(targets: TargetValues & { effectiveFrom?: string }): Promise<SavedTargets> {
  return request("PUT", "/targets", targets);
}

/** Only for targets that have not started yet. */
export async function deleteTargets(effectiveFrom: string): Promise<void> {
  await request("DELETE", `/targets/${effectiveFrom}`);
}

/** Those that are valid, newest first. */
export async function loadTokens(signal: AbortSignal): Promise<AccessToken[]> {
  return (await request<{ tokens: AccessToken[] }>("GET", "/tokens", undefined, signal)).tokens;
}

/** Never repeat this without the user: each request that arrives creates another token. */
export function createToken(kind: ClientKind, label: string): Promise<CreatedToken> {
  return request("POST", "/tokens", { kind, label });
}

export async function revokeToken(id: string): Promise<void> {
  await request("DELETE", `/tokens/${id}`);
}

export function loadConnection(id: string, signal: AbortSignal): Promise<ConnectionRequest> {
  return request("GET", `/connections/${id}`, undefined, signal);
}

/**
 * Never repeat this: the first one that arrives ends the request.
 *
 * @returns the address of the app to go to. It has the code, so never show, store or log it.
 */
export function decideConnection(id: string, allow: boolean): Promise<{ redirectTo: string }> {
  return request("POST", `/connections/${id}`, { allow });
}
