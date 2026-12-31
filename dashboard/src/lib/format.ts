/** Formats values of the API for the browser's language. Nothing here changes a value. */

function languages(): readonly string[] {
  return navigator.languages;
}

export function formatNumber(value: number): string {
  return new Intl.NumberFormat(languages()).format(value);
}

/** For "over by 180", which the API sends as a remaining value of -180. */
export function formatWithoutSign(value: number): string {
  return new Intl.NumberFormat(languages(), { signDisplay: "never" }).format(value);
}

/** For fields of forms: without thousands separators, which `parseNumber` refuses. */
export function formatForInput(value: number): string {
  return new Intl.NumberFormat(languages(), { useGrouping: false, numberingSystem: "latn" }).format(value);
}

/** For the API's whole percentages: 66 becomes "66%". */
export function formatPercent(value: number): string {
  return new Intl.NumberFormat(languages(), { style: "unit", unit: "percent" }).format(value);
}

/** Digits only, because the texts around it are English whatever the browser's language is. */
export function formatDate(date: string): string {
  return new Intl.DateTimeFormat(languages(), {
    timeZone: "UTC",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(new Date(`${date}T00:00:00Z`));
}

/** In English, like the texts around it: "Monday". */
export function formatWeekday(date: string): string {
  return new Intl.DateTimeFormat("en", { timeZone: "UTC", weekday: "long" }).format(new Date(`${date}T00:00:00Z`));
}

export function formatTime(instant: string, timezone: string): string {
  return new Intl.DateTimeFormat(languages(), {
    timeZone: intlTimezone(timezone),
    hour: "numeric",
    minute: "2-digit",
  }).format(new Date(instant));
}

/** Date and time on the clock of this device, for instants that belong to no day of the diary. */
export function formatInstant(instant: string): string {
  return new Intl.DateTimeFormat(languages(), {
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "numeric",
    minute: "2-digit",
  }).format(new Date(instant));
}

/** Text of the user inside of a sentence. The invisible characters keep other writing directions inside of the quotes. */
export function quote(text: string): string {
  return `“\u2068${text}\u2069”`;
}

/** The day of an instant in a timezone, as the API writes it: 2026-12-29. */
export function dateIn(timezone: string, milliseconds: number): string {
  const parts = new Intl.DateTimeFormat("en", {
    timeZone: intlTimezone(timezone),
    calendar: "gregory",
    numberingSystem: "latn",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(new Date(milliseconds));
  const part = (type: string) => parts.find((candidate) => candidate.type === type)?.value;
  return `${part("year")}-${part("month")}-${part("day")}`;
}

/**
 * The day that is today for the server now. Counts from its time, so that a wrong clock of this device does not matter.
 *
 * @param arrivedAt time of this device when the data arrived
 */
export function todayAt({ timezone, updatedAt }: { timezone: string; updatedAt: string }, arrivedAt: number): string {
  return dateIn(timezone, Date.parse(updatedAt) + Date.now() - arrivedAt);
}

/** The time of an instant in a timezone, as forms need it: 07:15. */
export function timeIn(timezone: string, milliseconds: number): string {
  return new Intl.DateTimeFormat("en", {
    timeZone: intlTimezone(timezone),
    numberingSystem: "latn",
    hourCycle: "h23",
    hour: "2-digit",
    minute: "2-digit",
  }).format(new Date(milliseconds));
}

/** Tells whether times on the screen differ from the clock of this device. */
export function isOtherTimezone(timezone: string, instant: string): boolean {
  const time = (timeZone?: string) =>
    new Intl.DateTimeFormat("en", { timeZone, dateStyle: "short", timeStyle: "short" }).format(new Date(instant));
  return time() !== time(intlTimezone(timezone));
}

/** Java also accepts offsets such as "UTC+02:00" and "Z", which browsers know only as "+02:00" and "UTC". */
function intlTimezone(timezone: string): string {
  return timezone === "Z" ? "UTC" : timezone.replace(/^(?:UTC|GMT|UT)(?=[+-])/, "");
}
