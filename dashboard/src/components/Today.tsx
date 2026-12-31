"use client";

import { useRef, useState } from "react";
import { ApiError, logOut } from "@/lib/api";
import { formatDate } from "@/lib/format";
import { useToday } from "@/lib/useToday";
import { DayScreen } from "./DayScreen";
import { ErrorMessage } from "./ErrorMessage";

export interface PageProps {
  /** After logging in, the focused form is gone, so the focus needs a new place. */
  focusHeading: boolean;
  onUnauthorized: (dataWasShown: boolean) => void;
  onLoggedOut: () => void;
}

export function Today({ focusHeading, onUnauthorized, onLoggedOut }: PageProps) {
  const loaded = useToday(onUnauthorized);
  const { day, pause, resume } = loaded;
  const [logoutError, setLogoutError] = useState<ApiError | null>(null);
  const loggingOut = useRef(false);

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

  return (
    <DayScreen
      page="today"
      loaded={loaded}
      focusHeading={focusHeading}
      subtitle={day && <time dateTime={day.date}>{formatDate(day.date)}</time>}
      actions={
        <button type="button" onClick={endSession}>
          Log out
        </button>
      }
      alert={
        logoutError && (
          <>
            <strong>You are still logged in.</strong> <ErrorMessage error={logoutError} />
          </>
        )
      }
      onRefresh={() => setLogoutError(null)}
    />
  );
}
