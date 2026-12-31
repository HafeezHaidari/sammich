/** Calculates with days as the API writes them: 2026-12-29. Always in UTC, so the timezone of this device never matters. */

/** The days the API accepts. */
export const FIRST_DAY = "2000-01-01";
const LAST_DAY = "2099-12-31";

/** Whether the text is a day that exists and that the API accepts. */
export function isDay(text: string): boolean {
  // JavaScript turns February 30 into March 1, so the text is compared.
  return /^\d{4}-\d{2}-\d{2}$/.test(text) && text >= FIRST_DAY && text <= LAST_DAY && addDays(text, 0) === text;
}

/** For example "2026-12-29" and 3 become "2027-01-01". */
export function addDays(day: string, days: number): string {
  const [year, month, date] = day.split("-").map(Number);
  return new Date(Date.UTC(year!, month! - 1, date! + days)).toISOString().slice(0, 10);
}

/** The Monday of the week with this day, in every language. */
export function mondayOf(day: string): string {
  const daysSinceMonday = (new Date(`${day}T00:00:00Z`).getUTCDay() + 6) % 7;
  return addDays(day, -daysSinceMonday);
}
