import { type Day, loadToday } from "./api";
import { todayAt } from "./history";
import { type Loaded, useLoad } from "./useLoad";

export { REFRESH_INTERVAL_MS } from "./useLoad";

export type LoadedDay = Omit<Loaded<Day>, "data"> & { day: Day | null };

/** @param onUnauthorized called once after a 401, with whether a day was on the screen. No request follows. */
export function useToday(onUnauthorized: (dayWasShown: boolean) => void): LoadedDay {
  const { data: day, ...rest } = useLoad(loadToday, onUnauthorized, withoutYesterday);
  return { day, ...rest };
}

/** Data of yesterday must never look like today's, even if the next refresh fails. */
function withoutYesterday(day: Day, arrivedAt: number): Day | null {
  return todayAt(day, arrivedAt) === day.date ? day : null;
}
