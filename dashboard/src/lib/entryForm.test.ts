import { describe, expect, it } from "vitest";
import type { Entry } from "./api";
import { changesOf, changesOfEdited, inputOf } from "./entryForm";

const PRODUCT: Entry = {
  id: "0b8f7c52-6f0e-4c43-9d55-0f6b5a0c9e11",
  productId: "c0a4d6de-91a7-4f0b-8a44-5a3f6c1b7d20",
  name: "Example Skyr",
  estimated: false,
  amount: 187.5,
  basis: "G",
  kcal: 158,
  protein: 27.5,
  carbs: 10,
  fat: 0.5,
  eatenAt: "2026-12-29T23:15:42.123456Z",
};
const ESTIMATE: Entry = { ...PRODUCT, productId: null, name: "Banana", estimated: true, amount: null, basis: null };
const BERLIN = "Europe/Berlin";

const changed = (entry: Entry, change: object, uncertain = {}) =>
  changesOf(entry, BERLIN, { ...inputOf(entry, BERLIN), ...change }, uncertain);

it("shows date and time in the timezone of the day", () => {
  expect(inputOf(PRODUCT, BERLIN)).toEqual({ amount: "187.5", date: "2026-12-30", time: "00:15" });
  expect(inputOf(PRODUCT, "America/New_York")).toMatchObject({ date: "2026-12-29", time: "18:15" });
  expect(inputOf(ESTIMATE, "UTC+02:00")).toEqual({
    description: "Banana",
    kcal: "158",
    protein: "27.5",
    carbs: "10",
    fat: "0.5",
    date: "2026-12-30",
    time: "01:15",
  });
});

describe("only what was changed is sent", () => {
  it("nothing", () => {
    expect(changed(PRODUCT, {})).toEqual({ changes: {}, errors: {} });
    expect(changed(PRODUCT, { amount: "187,50" }).changes).toEqual({});
    expect(changed(ESTIMATE, { description: " Banana ", kcal: "158.0" }).changes).toEqual({});
  });

  it("the amount", () => expect(changed(PRODUCT, { amount: "200" }).changes).toEqual({ amount: 200 }));

  it("the time, without an offset", () => {
    expect(changed(PRODUCT, { time: "08:30" }).changes).toEqual({ eatenAt: "2026-12-30T08:30" });
    expect(changed(ESTIMATE, { date: "2026-12-28" }).changes).toEqual({ eatenAt: "2026-12-28T00:15" });
  });

  it("all five values of an estimate, because the API replaces them together", () => {
    expect(changed(ESTIMATE, { fat: "0,7" }).changes).toEqual({
      estimate: { description: "Banana", kcal: 158, protein: 27.5, carbs: 10, fat: 0.7 },
    });
    expect(changed(ESTIMATE, { description: "Apple" }).changes.estimate?.description).toBe("Apple");
  });

  it("and what may have been stored by an attempt that failed", () => {
    expect(changed(PRODUCT, {}, { amount: 200 }).changes).toEqual({ amount: 187.5 });
    expect(changed(PRODUCT, {}, { eatenAt: "2026-12-30T08:30" }).changes).toEqual({ eatenAt: "2026-12-30T00:15" });
    expect(Object.keys(changed(ESTIMATE, {}, { estimate: {} }).changes)).toEqual(["estimate"]);
  });
});

it("names every field that cannot be read", () => {
  expect(Object.keys(changed(PRODUCT, { amount: "1.234", time: "" }).errors)).toEqual(["amount", "eatenAt"]);
  expect(Object.keys(changed(ESTIMATE, { kcal: "", carbs: "-1", date: "" }).errors)).toEqual([
    "estimate.kcal",
    "estimate.carbs",
    "eatenAt",
  ]);
});

describe("a form that was edited", () => {
  const edited = (latest: Entry | undefined, input: object, isUpToDate: boolean) =>
    changesOfEdited(latest, PRODUCT, BERLIN, input, isUpToDate).changes;

  it("is compared with the newest data", () => {
    expect(edited(PRODUCT, { amount: "187.5" }, true)).toEqual({});
    // The form still shows 187.5, but another client has changed it.
    const latest = { ...PRODUCT, amount: 300, eatenAt: "2026-12-30T10:00:00Z" };
    expect(edited(latest, { amount: "187.5" }, true)).toEqual({ amount: 187.5 });
    expect(edited(latest, { amount: "300" }, true)).toEqual({});
  });

  it("is not compared with old data, or with an entry that is not there any more", () => {
    for (const latest of [PRODUCT, undefined]) {
      expect(edited(latest, { amount: "187.5" }, latest === undefined)).toEqual({ amount: 187.5 });
      expect(edited(latest, { time: "00:15" }, latest === undefined)).toEqual({ eatenAt: "2026-12-30T00:15" });
      expect(edited(latest, {}, latest === undefined)).toEqual({});
    }
    expect(changesOfEdited(ESTIMATE, ESTIMATE, BERLIN, { fat: "0.5" }, false).changes).toEqual({
      estimate: { description: "Banana", kcal: 158, protein: 27.5, carbs: 10, fat: 0.5 },
    });
  });
});
