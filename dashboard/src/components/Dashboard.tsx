"use client";

import { useCallback, useEffect, useState } from "react";
import { registerServiceWorker } from "@/lib/serviceWorker";
import { readStoredDay } from "@/lib/storedDay";
import { ConnectPage } from "./ConnectPage";
import { HistoryPage } from "./HistoryPage";
import { Login } from "./Login";
import { TargetsPage } from "./TargetsPage";
import { Today } from "./Today";
import { TokensPage } from "./TokensPage";

const PAGES = { today: Today, history: HistoryPage, targets: TargetsPage, tokens: TokensPage, connect: ConnectPage };

type Screen = { name: "page"; justLoggedIn: boolean } | { name: "login"; note: string | null };

const SESSION_ENDED = "Your session has ended. Log in again to continue.";

/** Some browsers, such as Safari, store the cookie only with HTTPS. Without this, the login would just appear again. */
const SESSION_NOT_KEPT = "Your password was right, but this browser did not keep the login. Open Sammich with https://.";

/**
 * The browser cannot see whether there is a session, because its cookie is hidden from scripts. So the page asks the
 * server, and a 401 leads to the login. Both have the same address, so the owner is on the same page afterwards.
 */
export function Dashboard({ page = "today" }: { page?: keyof typeof PAGES }) {
  const [screen, setScreen] = useState<Screen>({ name: "page", justLoggedIn: false });

  const onUnauthorized = useCallback((dataWasShown: boolean) => {
    setScreen((previous) => {
      const wasRefused = previous.name === "page" && previous.justLoggedIn;
      return { name: "login", note: dataWasShown ? SESSION_ENDED : wasRefused ? SESSION_NOT_KEPT : null };
    });
  }, []);

  useEffect(() => {
    // Removes a day that is over, on whatever page the owner starts.
    readStoredDay();
    // The page for agreeing never depends on stored files.
    if (page !== "connect") {
      void registerServiceWorker();
    }
  }, [page]);

  if (screen.name === "login") {
    return (
      <Login
        note={screen.note}
        isForApp={page === "connect"}
        onLoggedIn={() => setScreen({ name: "page", justLoggedIn: true })}
      />
    );
  }
  const Page = PAGES[page];
  return (
    <Page
      focusHeading={screen.justLoggedIn}
      onUnauthorized={onUnauthorized}
      onLoggedOut={() => setScreen({ name: "login", note: "You are logged out." })}
    />
  );
}
