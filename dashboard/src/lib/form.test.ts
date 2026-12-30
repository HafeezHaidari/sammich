import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "./api";
import { formatForInput } from "./format";
import { type FieldErrors, NUMBER_ERROR, parseNumber, requireNumber, splitErrors } from "./form";

afterEach(() => vi.restoreAllMocks());

describe("numbers", () => {
  it.each([
    ["250", 250],
    ["0", 0],
    ["007", 7],
    ["12.5", 12.5],
    ["12,5", 12.5],
    ["0,05", 0.05],
    [",5", 0.5],
    ["1234.56", 1234.56],
    [" 12,50 ", 12.5],
    ["\u00a012", 12],
  ])("%j is %d", (text, value) => expect(parseNumber(text)).toBe(value));

  it.each(["", " ", "\t", "\u00a0"])("%j is empty", (text) => expect(parseNumber(text)).toBeNull());

  it.each([
    // Could mean one thousand.
    "1.234",
    "1,234",
    "0.123",
    ".123",
    "1,234.5",
    "1.234,5",
    "1 234",
    "1\u202f234",
    "1'234",
    "12.",
    ".",
    ",",
    "1..2",
    "1,2,3",
    "-5",
    "+5",
    "−5",
    "1e3",
    "1E3",
    "0x10",
    "Infinity",
    "NaN",
    "12 g",
    "½",
    "٣",
    // Too large for a number of JavaScript, which would become null in JSON and so "no target".
    "9".repeat(400),
  ])("%j is refused", (text) => expect(parseNumber(text)).toBe("invalid"));

  it.each(["de-DE", "de-CH", "en-US", "en-IN", "fr-FR", "ar-EG", "fa-IR", "hi-IN"])("of the API can be sent back in %s", (language) => {
    vi.spyOn(navigator, "languages", "get").mockReturnValue([language]);
    for (const value of [0, 0.5, 187.5, 1234, 10000, 1234.56]) {
      expect(parseNumber(formatForInput(value))).toBe(value);
    }
  });

  it("are required for some fields", () => {
    const errors: FieldErrors = {};
    expect(requireNumber("amount", "12,5", errors)).toBe(12.5);
    expect(errors).toEqual({});
    requireNumber("kcal", " ", errors);
    requireNumber("fat", "1.234", errors);
    expect(errors).toEqual({ kcal: "Enter a number.", fat: NUMBER_ERROR });
  });
});

it("errors of the server go next to their field, all others are sentences", () => {
  const error = new ApiError("invalid", 400, null, [
    { field: "kcal", message: "must be at least 800" },
    { field: "kcal", message: "has too many digits" },
    { field: "unit", message: "is not allowed" },
    { field: null, message: "The request is not valid." },
  ]);
  expect(splitErrors(error, { kcal: "Energy" })).toEqual({
    fields: { kcal: "Energy must be at least 800. Energy has too many digits." },
    other: ["unit is not allowed.", "The request is not valid."],
  });
});
