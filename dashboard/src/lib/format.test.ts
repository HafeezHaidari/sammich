import { afterEach, describe, expect, it, vi } from "vitest";
import {
  dateIn,
  formatDate,
  formatForInput,
  formatInstant,
  formatNumber,
  formatPercent,
  formatTime,
  formatWeekday,
  formatWithoutSign,
  isOtherTimezone,
  quote,
  timeIn,
} from "./format";

function useLanguage(language: string) {
  vi.spyOn(navigator, "languages", "get").mockReturnValue([language]);
}

/** Intl uses different kinds of spaces between versions. */
const plain = (text: string) => text.replace(/\s/g, " ");

afterEach(() => vi.restoreAllMocks());

describe("numbers", () => {
  it("follow the language of the browser", () => {
    useLanguage("de-DE");
    expect(formatNumber(1450)).toBe("1.450");
    expect(formatNumber(98.5)).toBe("98,5");
    expect(plain(formatPercent(66))).toBe("66 %");
    useLanguage("en-US");
    expect(formatNumber(1450)).toBe("1,450");
    expect(formatNumber(98.5)).toBe("98.5");
    expect(formatPercent(108)).toBe("108%");
  });

  it("have no thousands separators in forms", () => {
    useLanguage("de-DE");
    expect(formatForInput(1450.5)).toBe("1450,5");
    useLanguage("en-US");
    expect(formatForInput(1450.5)).toBe("1450.5");
  });

  it("lose only their sign", () => {
    useLanguage("en-US");
    expect(formatWithoutSign(-1180.5)).toBe("1,180.5");
    expect(formatWithoutSign(0)).toBe("0");
  });
});

describe("dates and times", () => {
  it("follow the language of the browser", () => {
    useLanguage("de-DE");
    expect(formatDate("2026-12-29")).toBe("29.12.2026");
    expect(formatTime("2026-12-29T18:42:00Z", "Europe/Berlin")).toBe("19:42");
    useLanguage("en-US");
    expect(formatDate("2026-12-29")).toBe("12/29/2026");
    expect(plain(formatTime("2026-12-29T18:42:00Z", "Europe/Berlin"))).toBe("7:42 PM");
  });

  it("name the day of the week in English in every language", () => {
    useLanguage("de-DE");
    expect(formatWeekday("2026-12-28")).toBe("Monday");
    expect(formatWeekday("2027-01-03")).toBe("Sunday");
  });

  it("use the timezone of the server", () => {
    const newYear = Date.parse("2026-12-31T23:30:00Z");
    expect(dateIn("UTC", newYear)).toBe("2026-12-31");
    expect(dateIn("Europe/Berlin", newYear)).toBe("2027-01-01");
    expect(dateIn("America/New_York", newYear)).toBe("2026-12-31");
    expect(timeIn("Europe/Berlin", newYear)).toBe("00:30");
    expect(timeIn("America/New_York", newYear)).toBe("18:30");
  });

  it.each(["Z", "UTC", "UTC+02:00", "GMT-03:30", "+02:00"])("understand Java's timezone %s", (timezone) => {
    expect(dateIn(timezone, Date.parse("2026-06-15T12:00:00Z"))).toBe("2026-06-15");
  });

  it("notice another timezone than that of the device", () => {
    const own = Intl.DateTimeFormat().resolvedOptions().timeZone;
    expect(isOtherTimezone(own, "2026-12-29T18:42:00Z")).toBe(false);
    expect(isOtherTimezone("Pacific/Kiritimati", "2026-12-29T18:42:00Z")).toBe(true);
  });
});

it("instants follow the language and clock of this device", () => {
  const instant = new Date(2026, 11, 29, 19, 42).toISOString();
  useLanguage("de-DE");
  expect(formatInstant(instant)).toBe("29.12.2026, 19:42");
  useLanguage("en-US");
  expect(plain(formatInstant(instant))).toBe("12/29/2026, 7:42 PM");
});

it("quoted text cannot change the direction of its sentence", () => {
  expect(quote("هاتف")).toBe("“\u2068هاتف\u2069”");
});
