import { useCallback } from "react";
import { type HistoryDay, loadHistoryDay, loadWeek, type Week, withNewToday } from "./history";
import { type Loaded, useLoad } from "./useLoad";
import type { LoadedDay } from "./useToday";

type OnUnauthorized = (dataWasShown: boolean) => void;

/** @param day any day of the week, or null for the current week */
export function useWeek(day: string | null, onUnauthorized: OnUnauthorized): Loaded<Week> {
  const load = useCallback((signal: AbortSignal) => loadWeek(day, signal), [day]);
  return useLoad<Week>(load, onUnauthorized, withNewToday);
}

export function useHistoryDay(date: string, onUnauthorized: OnUnauthorized): LoadedDay & { today: string | null } {
  const load = useCallback((signal: AbortSignal) => loadHistoryDay(date, signal), [date]);
  const { data, ...rest } = useLoad<HistoryDay>(load, onUnauthorized, withNewToday);
  return { day: data?.day ?? null, today: data?.today ?? null, ...rest };
}
