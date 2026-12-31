"use client";

import { useEffect, useState } from "react";
import type { ApiError, ErrorKind } from "@/lib/api";

const TEXTS: Record<ErrorKind, { what: string; help: string }> = {
  unauthorized: { what: "You are not logged in.", help: "Reload the page and log in." },
  forbidden: { what: "The server refused this request.", help: "Reload the page and try again." },
  rateLimited: { what: "Too many failed attempts from your network.", help: "Try again later." },
  server: { what: "The server has a problem.", help: "Try again in a moment. If this stays, check the server's log." },
  unreachable: { what: "Sammich cannot be reached.", help: "Check your connection and that the server is running." },
  invalid: { what: "The server did not accept this.", help: "Check what you entered." },
  notFound: { what: "This no longer exists.", help: "Reload the page." },
};

/** These come from a proxy in front of Sammich that gets no answer from it. */
const GATEWAY_ERRORS = [502, 503, 504];

/** Says what happened and what helps. Place it inside of an element with role="alert". */
export function ErrorMessage({ error }: { error: ApiError }) {
  const { what, help } = TEXTS[GATEWAY_ERRORS.includes(error.status ?? 0) ? "unreachable" : error.kind];
  return (
    <>
      <strong>{what}</strong> {error.retryAt === null ? help : <RetryTime key={error.retryAt} at={error.retryAt} />}
    </>
  );
}

function RetryTime({ at }: { at: number }) {
  const [minutes, setMinutes] = useState(() => minutesUntil(at));

  useEffect(() => {
    const timer = setInterval(() => setMinutes(minutesUntil(at)), 1000);
    return () => clearInterval(timer);
  }, [at]);

  if (minutes <= 0) {
    return "You can try again now.";
  }
  // Screen readers announce the first text and not every minute.
  return <span aria-live="off">{`Try again in ${minutes} ${minutes === 1 ? "minute" : "minutes"}.`}</span>;
}

function minutesUntil(time: number): number {
  return Math.ceil((time - Date.now()) / 60_000);
}
