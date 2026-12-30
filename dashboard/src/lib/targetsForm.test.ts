import { expect, it } from "vitest";
import { inputOfTargets, isUnchanged, readTargets } from "./targetsForm";

const CURRENT = { effectiveFrom: "2026-12-29", kcal: 2200, protein: 150.5, carbs: null, fat: 70 };
const INPUT = inputOfTargets(CURRENT);

it("shows the targets of today, and an empty field for no target", () => {
  expect(INPUT).toEqual({ kcal: "2200", protein: "150.5", carbs: "", fat: "70", start: "today", date: "" });
  expect(inputOfTargets(null)).toMatchObject({ kcal: "", fat: "" });
});

it("leaves out the start date for today, so that the server decides which day it is", () => {
  const { targets, errors } = readTargets({ ...INPUT, date: "2027-01-05", protein: "" });
  expect(targets).toEqual({ kcal: 2200, protein: null, carbs: null, fat: 70 });
  expect("effectiveFrom" in targets).toBe(false);
  expect(errors).toEqual({});
  expect(readTargets({ ...INPUT, start: "later", date: "2027-01-05" }).targets.effectiveFrom).toBe("2027-01-05");
});

it("never takes a missing date for today or an unreadable number for no target", () => {
  expect(Object.keys(readTargets({ ...INPUT, start: "later", kcal: "2.200" }).errors)).toEqual(["kcal", "effectiveFrom"]);
});

it("notices when nothing would change", () => {
  expect(isUnchanged(readTargets(INPUT).targets, CURRENT)).toBe(true);
  expect(isUnchanged(readTargets(inputOfTargets(null)).targets, null)).toBe(true);
  expect(isUnchanged(readTargets({ ...INPUT, fat: "" }).targets, CURRENT)).toBe(false);
  expect(isUnchanged(readTargets({ ...INPUT, start: "later", date: "2027-01-05" }).targets, CURRENT)).toBe(false);
});
