"use client";

import { useEffect, useRef, useState } from "react";
import { ApiError, logOut } from "@/lib/api";
import { formatDate, formatTime, isOtherTimezone } from "@/lib/format";
import { useToday } from "@/lib/useToday";
import { Entries } from "./Entries";
import { ErrorMessage } from "./ErrorMessage";
import { Energy, Macro } from "./Nutrients";
import styles from "./Today.module.css";

interface Props {
  /** After logging in, the focused form is gone, so the focus needs a new place. */
  focusHeading: boolean;
  onUnauthorized: (dayWasShown: boolean) => void;
  onLoggedOut: () => void;
}

export function Today({ focusHeading, onUnauthorized, onLoggedOut }: Props) {
  const { day, error, loading, refresh, pause, resume } = useToday(onUnauthorized);
  const [logoutError, setLogoutError] = useState<ApiError | null>(null);
  const loggingOut = useRef(false);
  const heading = useRef<HTMLHeadingElement>(null);
  const retried = useRef(false);

  useEffect(() => {
    if (focusHeading) {
      heading.current?.focus();
    }
  }, [focusHeading]);

  // The button to try again disappears when it worked.
  useEffect(() => {
    if (error === null && retried.current) {
      retried.current = false;
      heading.current?.focus();
    }
  }, [error]);

  function refreshNow() {
    setLogoutError(null);
    refresh();
  }

  function retry() {
    retried.current = true;
    refreshNow();
  }

  async function endSession() {
    if (loggingOut.current) {
      return;
    }
    loggingOut.current = true;
    setLogoutError(null);
    // A request that arrives after the session has ended would count as a failed attempt.
    pause();
    try {
      await logOut();
      onLoggedOut();
    } catch (failure) {
      const reason = failure instanceof ApiError ? failure : new ApiError("server");
      if (reason.kind === "unauthorized") {
        onLoggedOut();
        return;
      }
      loggingOut.current = false;
      setLogoutError(reason);
      resume();
    }
  }

  const time = day && formatTime(day.updatedAt, day.timezone);
  const isOld = day !== null && error !== null;

  return (
    <main className={styles.page} aria-busy={loading}>
      <header className={styles.header}>
        <div>
          <h1 ref={heading} tabIndex={-1}>
            Today
          </h1>
          {day && <time dateTime={day.date}>{formatDate(day.date)}</time>}
        </div>
        <button type="button" onClick={endSession}>
          Log out
        </button>
      </header>

      <div role="alert">
        {logoutError && (
          <p className={styles.message}>
            <strong>You are still logged in.</strong> <ErrorMessage error={logoutError} />
          </p>
        )}
        {error && (
          <p className={styles.message}>
            <ErrorMessage error={error} />
            {isOld && ` You see old data from ${time}.`}
          </p>
        )}
      </div>
      {error && (
        <button type="button" className={styles.retry} aria-disabled={loading} onClick={retry}>
          {loading ? "Trying again …" : "Try again"}
        </button>
      )}

      {!day && !error && <p role="status">Loading …</p>}

      {day && (
        <>
          <div className={styles.columns}>
            <div className={styles.values}>
              {!day.targetsSet && (
                <p className={styles.card}>No targets are set. Ask Claude to suggest or set some.</p>
              )}
              <Energy kcal={day.kcal} />
              <section className={styles.card} aria-label="Macronutrients">
                <Macro name="Protein" value={day.protein} />
                <Macro name="Carbs" value={day.carbs} />
                <Macro name="Fat" value={day.fat} />
              </section>
            </div>
            <Entries day={day} />
          </div>
          <footer className={styles.footer}>
            <p>
              {isOld && <strong className={styles.old}>Old data</strong>} As of{" "}
              <time dateTime={day.updatedAt}>{time}</time>
              {isOtherTimezone(day.timezone, day.updatedAt) && ` (times in ${day.timezone})`}
            </p>
            <button type="button" aria-disabled={loading} onClick={refreshNow}>
              {loading ? "Refreshing …" : "Refresh"}
            </button>
          </footer>
        </>
      )}
    </main>
  );
}
