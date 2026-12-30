"use client";

import { useCallback, useState } from "react";
import { Login } from "./Login";
import { Today } from "./Today";

type Screen = { name: "today"; justLoggedIn: boolean } | { name: "login"; note: string | null };

const SESSION_ENDED = "Your session has ended. Log in again to continue.";

/** Some browsers, such as Safari, store the cookie only with HTTPS. Without this, the login would just appear again. */
const SESSION_NOT_KEPT = "Your password was right, but this browser did not keep the login. Open Sammich with https://.";

/**
 * The browser cannot see whether there is a session, because its cookie is hidden from scripts. So the today screen
 * asks the server, and a 401 leads to the login. Both have the same address.
 */
export function Dashboard() {
  const [screen, setScreen] = useState<Screen>({ name: "today", justLoggedIn: false });

  const onUnauthorized = useCallback((dayWasShown: boolean) => {
    setScreen((previous) => {
      const wasRefused = previous.name === "today" && previous.justLoggedIn;
      return { name: "login", note: dayWasShown ? SESSION_ENDED : wasRefused ? SESSION_NOT_KEPT : null };
    });
  }, []);

  if (screen.name === "login") {
    return <Login note={screen.note} onLoggedIn={() => setScreen({ name: "today", justLoggedIn: true })} />;
  }
  return (
    <Today
      focusHeading={screen.justLoggedIn}
      onUnauthorized={onUnauthorized}
      onLoggedOut={() => setScreen({ name: "login", note: "You are logged out." })}
    />
  );
}
