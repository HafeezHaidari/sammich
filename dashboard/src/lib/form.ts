import type { ApiError } from "./api";

/** What is wrong with a field, by the name the server uses for it. */
export type FieldErrors = Record<string, string>;

export const NUMBER_ERROR = "Enter only digits and at most 2 decimals, such as 1234 or 12.5.";

/** Digits with at most two decimals after a comma or a point. So 1.234 and 1,234 are refused: they could mean 1234. */
const NUMBER = /^(?:\d+(?:[.,]\d{1,2})?|[.,]\d{1,2})$/;

/** Returns null for an empty field. All limits are left to the server. */
export function parseNumber(text: string): number | null | "invalid" {
  const trimmed = text.trim();
  if (trimmed === "") {
    return null;
  }
  const value = NUMBER.test(trimmed) ? Number(trimmed.replace(",", ".")) : Infinity;
  // JSON has no infinity and would send null, which means "no target".
  return Number.isFinite(value) ? value : "invalid";
}

/** Like `parseNumber`, for a field that needs a value. Adds what is wrong to the errors. */
export function requireNumber(field: string, text: string, errors: FieldErrors): number {
  const value = parseNumber(text);
  if (value === null || value === "invalid") {
    errors[field] = value === null ? "Enter a number." : NUMBER_ERROR;
    return 0;
  }
  return value;
}

/**
 * Splits the server's errors into those next to a field and the others. The server writes them to follow the name of
 * the field, for example "must be at most 10000 g or ml".
 */
export function splitErrors(error: ApiError, labels: Record<string, string>): { fields: FieldErrors; other: string[] } {
  const fields: FieldErrors = {};
  const other: string[] = [];
  for (const { field, message } of error.errors) {
    const label = field === null ? undefined : labels[field];
    if (field === null) {
      other.push(sentence(message));
    } else if (label === undefined) {
      other.push(sentence(`${field} ${message}`));
    } else {
      fields[field] = [fields[field], sentence(`${label} ${message}`)].filter(Boolean).join(" ");
    }
  }
  return { fields, other };
}

function sentence(text: string): string {
  return text.endsWith(".") ? text : `${text}.`;
}
