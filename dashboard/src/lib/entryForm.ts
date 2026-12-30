import type { Entry, EntryChanges } from "./api";
import { dateIn, formatForInput, timeIn } from "./format";
import { type FieldErrors, requireNumber } from "./form";

/** The fields as text. Those that an entry does not have are missing. */
export interface EntryInput {
  amount?: string;
  description?: string;
  kcal?: string;
  protein?: string;
  carbs?: string;
  fat?: string;
  date: string;
  time: string;
}

const VALUES = ["kcal", "protein", "carbs", "fat"] as const;

/** What the form shows at first, with date and time in the timezone of the day. */
export function inputOf(entry: Entry, timezone: string): EntryInput {
  const instant = Date.parse(entry.eatenAt);
  const when = { date: dateIn(timezone, instant), time: timeIn(timezone, instant) };
  if (entry.amount !== null) {
    return { amount: formatForInput(entry.amount), ...when };
  }
  return {
    description: entry.name,
    kcal: formatForInput(entry.kcal),
    protein: formatForInput(entry.protein),
    carbs: formatForInput(entry.carbs),
    fat: formatForInput(entry.fat),
    ...when,
  };
}

/**
 * Returns only what the user changed. The API sends rounded values and the form shows minutes, so sending the others
 * back would lose decimals and seconds.
 *
 * @param always what to send also if it equals the entry
 */
export function changesOf(
  entry: Entry,
  timezone: string,
  input: EntryInput,
  always: Partial<Record<keyof EntryChanges, unknown>>,
): { changes: EntryChanges; errors: FieldErrors } {
  const changes: EntryChanges = {};
  const errors: FieldErrors = {};
  if (entry.amount !== null) {
    const amount = requireNumber("amount", input.amount ?? "", errors);
    if (amount !== entry.amount || always.amount !== undefined) {
      changes.amount = amount;
    }
  } else {
    const estimate = { description: (input.description ?? "").trim(), kcal: 0, protein: 0, carbs: 0, fat: 0 };
    for (const name of VALUES) {
      estimate[name] = requireNumber(`estimate.${name}`, input[name] ?? "", errors);
    }
    const isChanged = estimate.description !== entry.name || VALUES.some((name) => estimate[name] !== entry[name]);
    if (isChanged || always.estimate !== undefined) {
      changes.estimate = estimate;
    }
  }
  const before = inputOf(entry, timezone);
  if (input.date === "" || input.time === "") {
    errors.eatenAt = "Enter a date and a time.";
  } else if (input.date !== before.date || input.time !== before.time || always.eatenAt !== undefined) {
    changes.eatenAt = `${input.date}T${input.time}`;
  }
  return { changes, errors };
}

/**
 * Like `changesOf`, for a form in which the user has edited only some fields. The others follow the newest data.
 *
 * @param latest the entry in the data of the screen. Missing if it is not there any more.
 * @param shown the entry when the form was opened
 * @param edited the fields the user has edited, also if they have their first value again
 * @param isUpToDate whether the data of the screen may be compared with. If not, everything edited is sent.
 */
export function changesOfEdited(
  latest: Entry | undefined,
  shown: Entry,
  timezone: string,
  edited: Partial<EntryInput>,
  isUpToDate: boolean,
): { changes: EntryChanges; errors: FieldErrors } {
  const entry = latest ?? shown;
  const always: Partial<Record<keyof EntryChanges, true>> = {};
  if (latest === undefined || !isUpToDate) {
    for (const name of Object.keys(edited)) {
      always[name === "amount" ? "amount" : name === "date" || name === "time" ? "eatenAt" : "estimate"] = true;
    }
  }
  return changesOf(entry, timezone, { ...inputOf(entry, timezone), ...edited }, always);
}
