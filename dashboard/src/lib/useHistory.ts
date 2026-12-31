import { useCallback, useEffect } from "react";
import { type HistoryDay, loadHistoryDay, loadWeek, type Week, withNewToday } from "./history";
import { type Loaded, useLoad } from "./useLoad";
import type { LoadedDay } from "./useToday";

type OnUnauthorized = (dataWasShown: boolean) => void;

/** @param day any day of the week, or null for the current week */
export function useWeek(day: string | null, onUnauthorized: OnUnauthorized): Loaded<Week> {
  const load = useCallback((signal: AbortSignal) => loadWeek(day, signal), [day]);
  const loaded = useLoad<Week>(load, onUnauthorized, withNewToday);
  useRefreshAfterReturn(loaded.refresh);
  return loaded;
}

export function useHistoryDay(date: string, onUnauthorized: OnUnauthorized): LoadedDay & { today: string | null } {
  const load = useCallback((signal: AbortSignal) => loadHistoryDay(date, signal), [date]);
  const { data, ...rest } = useLoad<HistoryDay>(load, onUnauthorized, withNewToday);
  useRefreshAfterReturn(rest.refresh);
  return { day: data?.day ?? null, today: data?.today ?? null, ...rest };
}

/** Going back can show the page as it was left, for example a week from before one of its entries was changed. */
function useRefreshAfterReturn(refresh: () => void): void {
  useEffect(() => {
    const onPageShow = (event: PageTransitionEvent) => {
      if (event.persisted) {
        refresh();
      }
    };
    window.addEventListener("pageshow", onPageShow);
    return () => window.removeEventListener("pageshow", onPageShow);
  }, [refresh]);
}
