import { type Day, loadToday } from "./api";
import { dateIn } from "./format";
import { type Loaded, useLoad } from "./useLoad";

export { REFRESH_INTERVAL_MS } from "./useLoad";

export type Today = Omit<Loaded<Day>, "data"> & { day: Day | null };

/** @param onUnauthorized called once after a 401, with whether a day was on the screen. No request follows. */
export function useToday(onUnauthorized: (dayWasShown: boolean) => void): Today {
  const { data: day, ...rest } = useLoad(loadToday, onUnauthorized, isYesterday);
  return { day, ...rest };
}

/** Data of yesterday must never look like today's, even if the next refresh fails. */
function isYesterday(day: Day, arrivedAt: number): boolean {
  // Counts from the server's time, so that a wrong clock of this device does not matter.
  const now = Date.parse(day.updatedAt) + Date.now() - arrivedAt;
  return dateIn(day.timezone, now) !== day.date;
}
