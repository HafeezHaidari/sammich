import { useCallback, useEffect, useRef, useState } from "react";
import { ApiError, loadToday, type Day } from "./api";
import { dateIn } from "./format";

/** Returning to the tab refreshes at most this often. */
export const REFRESH_INTERVAL_MS = 30_000;

const DAY_CHECK_INTERVAL_MS = 10_000;

interface State {
  day: Day | null;
  /** Server time minus the time of this device when the day arrived, so that a wrong clock does not matter. */
  clockOffset: number;
  /** Why the last refresh failed. Together with a day, the day is old. */
  error: ApiError | null;
  loading: boolean;
}

export interface Today {
  day: Day | null;
  error: ApiError | null;
  loading: boolean;
  refresh: () => void;
  /** Stops all requests, for example while logging out. */
  pause: () => void;
  /** Repeats a request that was interrupted. */
  resume: () => void;
}

/** @param onUnauthorized called once after a 401, with whether a day was on the screen. No request follows. */
export function useToday(onUnauthorized: (dayWasShown: boolean) => void): Today {
  const [state, setState] = useState<State>({ day: null, clockOffset: 0, error: null, loading: true });
  const current = useRef(state);
  const running = useRef<AbortController | null>(null);
  const stopped = useRef(false);
  const wasInterrupted = useRef(false);
  const lastStart = useRef(0);

  const update = useCallback((change: Partial<State>) => {
    current.current = { ...current.current, ...change };
    setState(current.current);
  }, []);

  const load = useCallback(async () => {
    if (running.current || stopped.current) {
      return;
    }
    const controller = new AbortController();
    running.current = controller;
    lastStart.current = Date.now();
    try {
      const day = await loadToday(controller.signal);
      if (!controller.signal.aborted) {
        update({ day, clockOffset: Date.parse(day.updatedAt) - Date.now(), error: null, loading: false });
      }
    } catch (error) {
      if (controller.signal.aborted) {
        return;
      }
      if (error instanceof ApiError && error.kind === "unauthorized") {
        stopped.current = true;
        onUnauthorized(current.current.day !== null);
        return;
      }
      update({ error: error instanceof ApiError ? error : new ApiError("server"), loading: false });
    } finally {
      if (running.current === controller) {
        running.current = null;
      }
    }
  }, [onUnauthorized, update]);

  const refresh = useCallback(() => {
    if (!stopped.current) {
      update({ loading: true });
      void load();
    }
  }, [load, update]);

  const pause = useCallback(() => {
    stopped.current = true;
    wasInterrupted.current = running.current !== null;
    running.current?.abort();
    running.current = null;
  }, []);

  const resume = useCallback(() => {
    stopped.current = false;
    if (wasInterrupted.current) {
      refresh();
    }
  }, [refresh]);

  useEffect(() => {
    stopped.current = false;
    void load();
    return pause;
  }, [load, pause]);

  useEffect(() => {
    /** Data of yesterday must never look like today's, even if the next refresh fails. */
    const dropOldDay = () => {
      const { day, clockOffset } = current.current;
      const isOver = day !== null && dateIn(day.timezone, Date.now() + clockOffset) !== day.date;
      if (isOver) {
        update({ day: null, loading: true });
      }
      return isOver;
    };
    const onVisible = () => {
      if (document.visibilityState !== "visible" || stopped.current) {
        return;
      }
      if (dropOldDay() || Date.now() - lastStart.current >= REFRESH_INTERVAL_MS) {
        refresh();
      }
    };
    const onTick = () => {
      if (document.visibilityState === "visible" && !stopped.current && dropOldDay()) {
        refresh();
      }
    };
    document.addEventListener("visibilitychange", onVisible);
    const timer = setInterval(onTick, DAY_CHECK_INTERVAL_MS);
    return () => {
      document.removeEventListener("visibilitychange", onVisible);
      clearInterval(timer);
    };
  }, [refresh, update]);

  return { day: state.day, error: state.error, loading: state.loading, refresh, pause, resume };
}
