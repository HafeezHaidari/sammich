/**
 * The last day that the today screen has shown, for opening it without a connection. The only module that uses the
 * browser's storage. A storage that is missing, full or broken must never change anything else.
 */

import type { Day, Entry, Progress } from "./api";
import { isDay } from "./dates";
import { formatTime, todayAt } from "./format";

const KEY = "sammich.today";

export interface StoredDay {
  data: Day;
  /** Time of this device when it arrived. */
  arrivedAt: number;
}

export function storeDay(day: Day, arrivedAt: number): void {
  try {
    localStorage.setItem(KEY, JSON.stringify({ day, arrivedAt }));
  } catch {
    // There is no storage, or it is full.
  }
}

/** Call it at the logout and with every 401. */
export function removeStoredDay(): void {
  try {
    localStorage.removeItem(KEY);
  } catch {
    // There is no storage.
  }
}

/** Null if there is none that may be shown as today. It is removed then. */
export function readStoredDay(): StoredDay | null {
  try {
    const text = localStorage.getItem(KEY);
    if (text === null) {
      return null;
    }
    const stored = usable(text);
    if (stored === null) {
      removeStoredDay();
    }
    return stored;
  } catch {
    return null;
  }
}

function usable(text: string): StoredDay | null {
  try {
    const { day, arrivedAt } = JSON.parse(text);
    // A time in the future means that the clock was changed, so nobody knows how old the day is.
    if (!isNumber(arrivedAt) || arrivedAt > Date.now() || !isCompleteDay(day)) {
      return null;
    }
    return todayAt(day, arrivedAt) === day.date ? { data: day, arrivedAt } : null;
  } catch {
    // Not JSON, no object, or an unknown timezone.
    return null;
  }
}

/** Everything that the screen uses. Fails with an unknown timezone or an invalid time. */
function isCompleteDay(day: Day): boolean {
  formatTime(day.updatedAt, day.timezone);
  return (
    isText(day.date) &&
    isDay(day.date) &&
    isText(day.updatedAt) &&
    isText(day.timezone) &&
    [day.kcal, day.protein, day.carbs, day.fat].every(isProgress) &&
    typeof day.targetsSet === "boolean" &&
    isNumber(day.entryCount) &&
    isNumber(day.estimatedCount) &&
    Array.isArray(day.entries) &&
    day.entries.every((entry) => isEntry(entry, day.timezone))
  );
}

function isProgress({ consumed, target, remaining, percent }: Progress): boolean {
  return isNumber(consumed) && [target, remaining, percent].every((value) => value === null || isNumber(value));
}

function isEntry(entry: Entry, timezone: string): boolean {
  formatTime(entry.eatenAt, timezone);
  return (
    isText(entry.id) &&
    isText(entry.name) &&
    isText(entry.eatenAt) &&
    (entry.productId === null || isText(entry.productId)) &&
    typeof entry.estimated === "boolean" &&
    (entry.amount === null || isNumber(entry.amount)) &&
    [null, "G", "ML"].includes(entry.basis) &&
    [entry.kcal, entry.protein, entry.carbs, entry.fat].every(isNumber)
  );
}

const isText = (value: unknown): value is string => typeof value === "string";
const isNumber = (value: unknown): value is number => typeof value === "number" && Number.isFinite(value);
