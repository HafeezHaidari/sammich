import { type Day, type DaySummary, loadDay, loadDays, loadSummary } from "./api";
import { addDays, FIRST_DAY, isDay, mondayOf } from "./dates";
import { dateIn } from "./format";

/** What the address of the page asks for. A week without a day is the current one. */
export type HistoryAddress = { show: "week"; day: string | null } | { show: "day"; day: string };

/** Null if the address is not valid. Nothing of it may be sent then, because "../tokens/…" would be another endpoint. */
export function historyAddress(search: string): HistoryAddress | null {
  const parameters = [...new URLSearchParams(search)];
  if (parameters.length === 0) {
    return { show: "week", day: null };
  }
  const [name, day] = parameters[0]!;
  if (parameters.length > 1 || !isDay(day)) {
    return null;
  }
  return name === "week" ? { show: "week", day } : name === "date" ? { show: "day", day } : null;
}

/** The first week starts before the first day the API accepts, so its Monday would not be valid. */
export function weekHref(monday: string): string {
  return `/history?week=${monday < FIRST_DAY ? FIRST_DAY : monday}`;
}

/** Today has its own screen. */
export function dayHref(day: string, today: string): string {
  return day === today ? "/" : `/history?date=${day}`;
}

/** Which day the server calls today, and since when. */
interface ServerTime {
  today: string;
  timezone: string;
  updatedAt: string;
}

export interface Week extends ServerTime {
  monday: string;
  /** The oldest first. Without days after today, so none in a week that has not started. */
  days: DaySummary[];
}

export interface HistoryDay extends ServerTime {
  day: Day;
}

/** @param day any day of the week, or null for the current week */
export async function loadWeek(day: string | null, signal: AbortSignal): Promise<Week> {
  const { date: today, timezone, updatedAt } = await loadSummary(signal);
  const monday = mondayOf(day ?? today);
  const sunday = addDays(monday, 6);
  const from = monday < FIRST_DAY ? FIRST_DAY : monday;
  const to = sunday > today ? today : sunday;
  const days = from > to ? [] : await loadDays(from, to, signal);
  return { today, timezone, updatedAt: days.at(-1)?.updatedAt ?? updatedAt, monday, days };
}

export async function loadHistoryDay(date: string, signal: AbortSignal): Promise<HistoryDay> {
  const { date: today } = await loadSummary(signal);
  const day = await loadDay(date, signal);
  return { today, timezone: day.timezone, updatedAt: day.updatedAt, day };
}

/** After midnight, the data stays, but its last day is not called today any more. */
export function withNewToday<T extends ServerTime>(data: T, arrivedAt: number): T {
  const today = todayAt(data, arrivedAt);
  return today === data.today ? data : { ...data, today };
}

/** Counts from the server's time, so that a wrong clock of this device does not matter. */
export function todayAt({ timezone, updatedAt }: Omit<ServerTime, "today">, arrivedAt: number): string {
  return dateIn(timezone, Date.parse(updatedAt) + Date.now() - arrivedAt);
}
