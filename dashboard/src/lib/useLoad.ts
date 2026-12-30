import { useCallback, useEffect, useRef, useState } from "react";
import { ApiError } from "./api";

/** Returning to the tab refreshes at most this often. */
export const REFRESH_INTERVAL_MS = 30_000;

const OVER_CHECK_INTERVAL_MS = 10_000;

interface State<T> {
  data: T | null;
  /** Time of this device when the data arrived. */
  arrivedAt: number;
  /** Why the last refresh failed. Together with data, the data is old. */
  error: ApiError | null;
  loading: boolean;
}

export interface Loaded<T> {
  data: T | null;
  error: ApiError | null;
  loading: boolean;
  refresh: () => void;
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

/**
 * Loads the data of a screen, and again when the user returns to the tab. The functions must stay the same between
 * renders.
 *
 * @param onUnauthorized called once after a 401, with whether data was on the screen. No request follows.
 * @param isOver whether the data may not be shown any more, for example because another day has started
 */
export function useLoad<T>(
  load: (signal: AbortSignal) => Promise<T>,
  onUnauthorized: (dataWasShown: boolean) => void,
  isOver?: (data: T, arrivedAt: number) => boolean,
): Loaded<T> {
  const [state, setState] = useState<State<T>>({ data: null, arrivedAt: 0, error: null, loading: true });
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
        update({ data, arrivedAt: Date.now(), error: null, loading: false });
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
      update({ error: error instanceof ApiError ? error : new ApiError("server"), loading: false });
    } finally {
      if (running.current === controller) {
        running.current = null;
      }
    }
  }, [load, onUnauthorized, update]);

  const refresh = useCallback(() => {
    if (!stopped.current) {
      update({ loading: true });
      void start();
    }
  }, [start, update]);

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
        // Whatever ran before may have been answered with the values from before the change.
        wasInterrupted.current = true;
        resume();
        return result;
      } catch (error) {
        if (error instanceof ApiError && error.kind === "unauthorized") {
          onUnauthorized(true);
        } else {
          resume();
        }
        throw error;
      }
    },
    [onUnauthorized, pause, resume],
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
    const dropIfOver = () => {
      const { data, arrivedAt } = current.current;
      const over = data !== null && isOver !== undefined && isOver(data, arrivedAt);
      if (over) {
        update({ data: null, loading: true });
      }
      return over;
    };
    const onVisible = () => {
      if (document.visibilityState !== "visible" || stopped.current) {
        return;
      }
      if (dropIfOver() || Date.now() - lastStart.current >= REFRESH_INTERVAL_MS) {
        refresh();
      }
    };
    const onTick = () => {
      if (document.visibilityState === "visible" && !stopped.current && dropIfOver()) {
        refresh();
      }
    };
    document.addEventListener("visibilitychange", onVisible);
    const timer = isOver && setInterval(onTick, OVER_CHECK_INTERVAL_MS);
    return () => {
      document.removeEventListener("visibilitychange", onVisible);
      clearInterval(timer);
    };
  }, [isOver, refresh, update]);

  const { data, error, loading } = state;
  return { data, error, loading, refresh, change, pause, resume };
}
