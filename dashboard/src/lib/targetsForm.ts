import type { Targets, TargetValues } from "./api";
import { formatForInput } from "./format";
import { type FieldErrors, NUMBER_ERROR, parseNumber } from "./form";

export const TARGET_NAMES = ["kcal", "protein", "carbs", "fat"] as const;

/** The fields as text. */
export interface TargetsInput extends Record<(typeof TARGET_NAMES)[number], string> {
  start: "today" | "later";
  date: string;
}

/** Without a start date, the server decides which day today is. */
export type TargetsChange = TargetValues & { effectiveFrom?: string };

export function inputOfTargets(current: Targets | null): TargetsInput {
  const text = (value: number | null | undefined) => (typeof value === "number" ? formatForInput(value) : "");
  return {
    kcal: text(current?.kcal),
    protein: text(current?.protein),
    carbs: text(current?.carbs),
    fat: text(current?.fat),
    start: "today",
    date: "",
  };
}

/** An empty value means no target. */
export function readTargets(input: TargetsInput): { targets: TargetsChange; errors: FieldErrors } {
  const targets: TargetsChange = { kcal: null, protein: null, carbs: null, fat: null };
  const errors: FieldErrors = {};
  for (const name of TARGET_NAMES) {
    const value = parseNumber(input[name]);
    if (value === "invalid") {
      errors[name] = NUMBER_ERROR;
    } else {
      targets[name] = value;
    }
  }
  if (input.start === "later") {
    // Browsers also return nothing for a date that is not complete. It must not count as today.
    if (input.date === "") {
      errors.effectiveFrom = "Enter a start date.";
    }
    targets.effectiveFrom = input.date;
  }
  return { targets, errors };
}

export function hasNoValue(targets: TargetValues): boolean {
  return TARGET_NAMES.every((name) => targets[name] === null);
}

/** Whether saving from today on would change nothing. */
export function isUnchanged(targets: TargetsChange, current: Targets | null): boolean {
  return (
    targets.effectiveFrom === undefined && TARGET_NAMES.every((name) => targets[name] === (current?.[name] ?? null))
  );
}
