import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Day } from "./api";
import { readStoredDay, removeStoredDay, storeDay } from "./storedDay";

const KEY = "sammich.today";
const EVENING = Date.parse("2026-12-29T18:42:00Z");
const progress = { consumed: 105, target: 2200, remaining: 2095, percent: 5 };
const none = { consumed: 1.3, target: null, remaining: null, percent: null };
const day: Day = {
  date: "2026-12-29",
  timezone: "Europe/Berlin",
  updatedAt: "2026-12-29T18:42:00Z",
  kcal: progress,
  protein: none,
  carbs: none,
  fat: none,
  targetsSet: true,
  entryCount: 1,
  estimatedCount: 1,
  entries: [
    {
      id: "7d1f0f0e-2b7c-4f43-8a35-0c6f1c1f9a10",
      productId: null,
      name: "Banana",
      estimated: true,
      amount: null,
      basis: null,
      kcal: 105,
      protein: 1.3,
      carbs: 27,
      fat: 0.4,
      eatenAt: "2026-12-29T10:30:00Z",
    },
  ],
};

beforeEach(() => vi.useFakeTimers({ now: EVENING }));
afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  vi.useRealTimers();
  localStorage.clear();
});

it("keeps one day with the time it arrived", () => {
  expect(readStoredDay()).toBeNull();
  storeDay({ ...day, entryCount: 0 }, EVENING - 1000);
  storeDay(day, EVENING);
  expect(readStoredDay()).toEqual({ data: day, arrivedAt: EVENING });
  expect(Object.keys(localStorage)).toEqual([KEY]);
  removeStoredDay();
  expect(localStorage).toHaveLength(0);
});

describe("midnight in the server's timezone", () => {
  /** 23:00 UTC in winter. */
  const MIDNIGHT = Date.parse("2026-12-29T23:00:00Z");

  it.each([0, 2 * 86_400_000, -3 * 3_600_000])("counts, with a clock of the device that is wrong by %d ms", (wrong) => {
    storeDay(day, EVENING + wrong);
    vi.setSystemTime(MIDNIGHT - 1 + wrong);
    expect(readStoredDay()?.data).toEqual(day);
    vi.setSystemTime(MIDNIGHT + wrong);
    expect(readStoredDay()).toBeNull();
    expect(localStorage).toHaveLength(0);
  });

  it("counts for a day that was already over when it arrived", () => {
    storeDay({ ...day, updatedAt: "2026-12-29T23:00:01Z" }, EVENING);
    expect(readStoredDay()).toBeNull();
  });
});

it("does not trust a day that arrived in the future, because the clock was changed", () => {
  storeDay(day, EVENING);
  vi.setSystemTime(EVENING - 60_000);
  expect(readStoredDay()).toBeNull();
});

const entry = day.entries[0]!;
it.each([
  ["empty text", ""],
  ["no JSON", "{"],
  ["null", "null"],
  ["a list", "[]"],
  ["a number", "7"],
  ["another object", '{"example": true}'],
  ["a day without a time", { day }],
  ["a time as text", { day, arrivedAt: String(EVENING) }],
  ["no day", { arrivedAt: EVENING }],
  ["a date that does not exist", { day: { ...day, date: "2026-02-30" } }],
  ["an unknown timezone", { day: { ...day, timezone: "Example/Nowhere" } }],
  ["an invalid time", { day: { ...day, updatedAt: "yesterday" } }],
  ["a value as text", { day: { ...day, kcal: { ...progress, consumed: "105" } } }],
  ["a missing target", { day: { ...day, fat: { consumed: 1 } } }],
  ["a missing value", { day: { ...day, protein: undefined } }],
  ["no entries", { day: { ...day, entries: undefined } }],
  ["an entry that is null", { day: { ...day, entries: [null] } }],
  ["an entry without a name", { day: { ...day, entries: [{ ...entry, name: undefined }] } }],
  ["an entry with an object as name", { day: { ...day, entries: [{ ...entry, name: {} }] } }],
  ["an entry with an invalid time", { day: { ...day, entries: [{ ...entry, eatenAt: "noon" }] } }],
  ["an entry with an unknown basis", { day: { ...day, entries: [{ ...entry, basis: "OZ" }] } }],
])("shows and keeps nothing with %s", (_, value) => {
  const isComplete = typeof value === "string" || !("day" in value) || Object.keys(value).length > 1;
  localStorage.setItem(
    KEY,
    typeof value === "string" ? value : JSON.stringify(isComplete || value.day === day ? value : { arrivedAt: EVENING, ...value }),
  );
  expect(readStoredDay()).toBeNull();
  expect(localStorage).toHaveLength(0);
});

it("does nothing without a storage or with a full one", () => {
  vi.stubGlobal("localStorage", undefined);
  storeDay(day, EVENING);
  removeStoredDay();
  expect(readStoredDay()).toBeNull();

  const refuse = () => {
    throw new DOMException("Refused", "QuotaExceededError");
  };
  vi.stubGlobal("localStorage", { getItem: refuse, setItem: refuse, removeItem: refuse });
  storeDay(day, EVENING);
  removeStoredDay();
  expect(readStoredDay()).toBeNull();
});
