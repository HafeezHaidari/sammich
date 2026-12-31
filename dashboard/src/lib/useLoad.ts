import { useCallback, useEffect, useRef, useState } from "react";
import { ApiError } from "./api";

/** Returning to the tab refreshes at most this often. */
export const REFRESH_INTERVAL_MS = 30_000;

const EXPIRY_CHECK_INTERVAL_MS = 10_000;

interface State<T> {
  data: T | null;
  /** Time of this device when the data arrived. */
  arrivedAt: number;
  /** Why the last refresh failed. Together with data, the data is old. */
  error: ApiError | null;
  loading: boolean;
  isUpToDate: boolean;
}

export interface Loaded<T> {
  data: T | null;
  error: ApiError | null;
  loading: boolean;
  /**
   * Whether a form may compare with the data. False from a change that was stored, or may have been, and from a failed
   * refresh, until the next refresh works.
   */
  isUpToDate: boolean;
  refresh: () => void;
  /**
   * Loads the data again if it is not up to date. Call it after a failed change, or when the dialog of the change
   * closes. Returns whether it was necessary.
   */
  refreshIfOld: () => boolean;
  /**
   * Sends a change and then loads the data again. No other request runs in the meantime, so an earlier answer can
   * never replace the new data, and an ended session causes a single 401. Fails only if the change itself fails.
   */
  change: <R>(send: () => Promise<R>) => Promise<R>;
  /** Stops all requests, for example while logging out. */
  pause: () => void;
  /** Repeats a request that was interrupted. */
  resume: () => void;
}

/** Keeps the last data for the next visit. */
export interface Store<T> {
  /** What may still be shown, with the time of this device when it arrived. */
  read: () => { data: T; arrivedAt: number } | null;
  write: (data: T, arrivedAt: number) => void;
}

/** Whether the change may have been stored although it failed, because no clear answer arrived. */
export function isUnclear(error: unknown): boolean {
  return !(error instanceof ApiError) || error.kind === "unreachable" || error.kind === "server";
}

/**
 * Loads the data of a screen, and again when the user returns to the tab, goes back to the page
 * or has a connection again. The functions and the store must stay the same between renders.
 *
 * @param onUnauthorized called once after a 401, with whether data was on the screen. No request follows.
 * @param expire what may still be shown of the data, for example after another day has started: the same object if nothing
 *   has changed, or null for nothing. Anything else than the same object also loads the data again.
 * @param store gets all data that arrives. What it has is shown, with the error, if Sammich cannot be reached and there is
 *   no other data.
 */
export function useLoad<T>(
  load: (signal: AbortSignal) => Promise<T>,
  onUnauthorized: (dataWasShown: boolean) => void,
  expire?: (data: T, arrivedAt: number) => T | null,
  store?: Store<T>,
): Loaded<T> {
  const [state, setState] = useState<State<T>>({
    data: null,
    arrivedAt: 0,
    error: null,
    loading: true,
    isUpToDate: false,
  });
  const current = useRef(state);
  const running = useRef<AbortController | null>(null);
  const stopped = useRef(false);
  const left = useRef(false);
  const wasInterrupted = useRef(false);
  const lastStart = useRef(0);

  const update = useCallback((change: Partial<State<T>>) => {
    current.current = { ...current.current, ...change };
    setState(current.current);
  }, []);

  const start = useCallback(async () => {
    if (running.current || stopped.current) {
      return;
    }
    const controller = new AbortController();
    running.current = controller;
    lastStart.current = Date.now();
    try {
      const data = await load(controller.signal);
      if (!controller.signal.aborted) {
        const arrivedAt = Date.now();
        update({ data, arrivedAt, error: null, loading: false, isUpToDate: true });
        store?.write(data, arrivedAt);
      }
    } catch (error) {
      if (controller.signal.aborted) {
        return;
      }
      if (error instanceof ApiError && error.kind === "unauthorized") {
        stopped.current = true;
        onUnauthorized(current.current.data !== null);
        return;
      }
      const reason = error instanceof ApiError ? error : new ApiError("server");
      // Not after a 429, because only a session that is not valid gets it here.
      const stored = current.current.data === null && isUnclear(reason) ? store?.read() : null;
      update({ ...stored, error: reason, loading: false, isUpToDate: false });
    } finally {
      if (running.current === controller) {
        running.current = null;
      }
    }
  }, [load, onUnauthorized, store, update]);

  const refresh = useCallback(() => {
    if (!stopped.current) {
      update({ loading: true });
      void start();
    }
  }, [start, update]);

  const refreshIfOld = useCallback(() => {
    const isOld = !current.current.isUpToDate;
    if (isOld) {
      refresh();
    }
    return isOld;
  }, [refresh]);

  const pause = useCallback(() => {
    stopped.current = true;
    wasInterrupted.current = running.current !== null;
    running.current?.abort();
    running.current = null;
  }, []);

  const resume = useCallback(() => {
    if (left.current) {
      return;
    }
    stopped.current = false;
    if (wasInterrupted.current) {
      refresh();
    }
  }, [refresh]);

  const change = useCallback(
    async <R>(send: () => Promise<R>): Promise<R> => {
      pause();
      try {
        const result = await send();
        update({ isUpToDate: false });
        // Whatever ran before may have been answered with the values from before the change.
        wasInterrupted.current = true;
        resume();
        return result;
      } catch (error) {
        if (error instanceof ApiError && error.kind === "unauthorized") {
          onUnauthorized(true);
        } else {
          if (isUnclear(error)) {
            update({ isUpToDate: false });
          }
          resume();
        }
        throw error;
      }
    },
    [onUnauthorized, pause, resume, update],
  );

  useEffect(() => {
    stopped.current = false;
    left.current = false;
    void start();
    return () => {
      left.current = true;
      pause();
    };
  }, [start, pause]);

  useEffect(() => {
    const hasExpired = () => {
      const { data, arrivedAt } = current.current;
      const rest = data !== null && expire !== undefined ? expire(data, arrivedAt) : data;
      if (rest === data) {
        return false;
      }
      update({ data: rest, loading: true, isUpToDate: false });
      return true;
    };
    const onVisible = () => {
      if (document.visibilityState !== "visible" || stopped.current) {
        return;
      }
      if (hasExpired() || Date.now() - lastStart.current >= REFRESH_INTERVAL_MS) {
        refresh();
      }
    };
    const onTick = () => {
      if (document.visibilityState === "visible" && !stopped.current && hasExpired()) {
        refresh();
      }
    };
    document.addEventListener("visibilitychange", onVisible);
    const timer = expire && setInterval(onTick, EXPIRY_CHECK_INTERVAL_MS);
    return () => {
      document.removeEventListener("visibilitychange", onVisible);
      clearInterval(timer);
    };
  }, [expire, refresh, update]);

  // Browsers can keep a page in memory and show it as it was left, with values from before a change on another page.
  useEffect(() => {
    const onPageHide = ({ persisted }: PageTransitionEvent) => {
      // Its answer could be from before such a change, too.
      if (persisted && !stopped.current) {
        running.current?.abort();
        running.current = null;
      }
    };
    const onPageShow = ({ persisted }: PageTransitionEvent) => {
      if (!persisted) {
        return;
      }
      if (stopped.current) {
        // Only if the page goes on after what has stopped it, for example a change without an answer.
        wasInterrupted.current = true;
      } else {
        refresh();
      }
    };
    const onOnline = () => {
      if (stopped.current) {
        wasInterrupted.current = true;
      } else {
        // A request from before could wait for its answer until the timeout.
        running.current?.abort();
        running.current = null;
        refresh();
      }
    };
    window.addEventListener("pagehide", onPageHide);
    window.addEventListener("pageshow", onPageShow);
    window.addEventListener("online", onOnline);
    return () => {
      window.removeEventListener("pagehide", onPageHide);
      window.removeEventListener("pageshow", onPageShow);
      window.removeEventListener("online", onOnline);
    };
  }, [refresh]);

  const { data, error, loading, isUpToDate } = state;
  return { data, error, loading, isUpToDate, refresh, refreshIfOld, change, pause, resume };
}
