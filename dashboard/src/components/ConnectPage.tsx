"use client";

import { type ReactNode, type RefObject, useCallback, useEffect, useRef, useState, useSyncExternalStore } from "react";
import { flushSync } from "react-dom";
import { ApiError, type ConnectionRequest, decideConnection, loadConnection } from "@/lib/api";
import { connectionRequestId } from "@/lib/connectionRequest";
import { isUnclear, useLoad } from "@/lib/useLoad";
import { Brand } from "./Brand";
import styles from "./ConnectPage.module.css";
import { ErrorMessage } from "./ErrorMessage";
import formStyles from "./Form.module.css";
import { WarningIcon } from "./Icons";
import type { PageProps } from "./Today";

/**
 * Both buttons do nothing for this long after they appeared. The second click of a double click on "Log in", or on a
 * window of a stranger that closes over this page, would otherwise hit them.
 */
const READY_AFTER_MS = 1000;

/** How a decision ended. After each of these, it is never offered again. */
type Outcome = "allowed" | "refused" | "ended" | "unreachable" | "server";

const neverChanges = () => () => {};

/**
 * The page on which the owner allows or refuses an app, see "Page for agreeing" in docs/ARCHITECTURE.md. It has no links,
 * so that nothing leads away from the decision by accident.
 */
export function ConnectPage({ focusHeading, onUnauthorized }: PageProps) {
  // The page is built without an address, so the first render does not know it.
  const search = useSyncExternalStore(neverChanges, () => location.search, () => null);
  if (search === null) {
    return <Loading moveFocus={focusHeading} />;
  }
  const id = connectionRequestId(search);
  if (id === null) {
    return <Ended moveFocus={focusHeading} />;
  }
  return <Request id={id} focusHeading={focusHeading} onUnauthorized={onUnauthorized} />;
}

interface RequestProps {
  id: string;
  focusHeading: boolean;
  onUnauthorized: (dataWasShown: boolean) => void;
}

function Request({ id, focusHeading, onUnauthorized }: RequestProps) {
  const [outcome, setOutcome] = useState<Outcome | null>(null);
  const [decisionError, setDecisionError] = useState<ApiError | null>(null);
  const [deciding, setDeciding] = useState<"allow" | "refuse" | null>(null);
  /** Whether the heading of the next text gets the focus, because the control that had it is gone. */
  const [moveFocus, setMoveFocus] = useState(focusHeading);
  const running = useRef(false);

  // That a request does not exist is an answer and no error, so there is no button to try again.
  const load = useCallback(
    async (signal: AbortSignal): Promise<ConnectionRequest | "ended"> => {
      try {
        return await loadConnection(id, signal);
      } catch (failure) {
        if (failure instanceof ApiError && failure.kind === "notFound") {
          return "ended";
        }
        throw failure;
      }
    },
    [id],
  );
  const { data: request, error, loading, refresh, pause, resume } = useLoad(load, onUnauthorized);

  async function decide(allow: boolean) {
    if (running.current) {
      return;
    }
    running.current = true;
    setDeciding(allow ? "allow" : "refuse");
    setDecisionError(null);
    // Nothing may load the request while it is being decided, and nothing afterwards.
    pause();
    try {
      const { redirectTo } = await decideConnection(id, allow);
      // On the screen before the browser leaves, because it may keep the page for going back.
      end(allow ? "allowed" : "refused");
      // Replaces this page in the history. The address has the code, so it is never shown, stored or logged.
      location.replace(redirectTo);
    } catch (failure) {
      if (failure instanceof ApiError && failure.kind === "unauthorized") {
        onUnauthorized(true);
      } else if (failure instanceof ApiError && failure.kind === "notFound") {
        end("ended");
      } else if (isUnclear(failure)) {
        // Never repeated: it may be stored, and without the answer nobody has the code.
        end(failure instanceof ApiError && failure.kind === "unreachable" ? "unreachable" : "server");
      } else {
        // The server has refused it, so surely nothing was stored.
        running.current = false;
        setDeciding(null);
        setDecisionError(failure as ApiError);
        resume();
      }
    }
  }

  function end(result: Outcome) {
    flushSync(() => {
      setMoveFocus(true);
      setOutcome(result);
    });
  }

  if (outcome === "ended" || request === "ended") {
    return <Ended moveFocus={moveFocus} />;
  }
  if (outcome === "allowed" || outcome === "refused") {
    return <Decided allowed={outcome === "allowed"} moveFocus={moveFocus} />;
  }
  if (outcome !== null) {
    return <Unanswered reason={outcome} moveFocus={moveFocus} />;
  }
  // The content of a request never changes, so a failed refresh does not matter while it is on the screen.
  if (request !== null) {
    return (
      <Question request={request} deciding={deciding} error={decisionError} moveFocus={moveFocus} onDecide={decide} />
    );
  }
  if (error === null) {
    return <Loading moveFocus={moveFocus} />;
  }
  return (
    <Frame>
      <Heading moveFocus={moveFocus}>Connect an app</Heading>
      <p role="alert">
        <ErrorMessage error={error} />
      </p>
      <button
        type="button"
        aria-disabled={loading}
        onClick={() => {
          setMoveFocus(true);
          refresh();
        }}
      >
        {loading ? "Trying again …" : "Try again"}
      </button>
    </Frame>
  );
}

function Frame({ busy = false, children }: { busy?: boolean; children: ReactNode }) {
  return (
    <main className="narrow" aria-busy={busy}>
      <Brand />
      <div className="card">{children}</div>
    </main>
  );
}

/** Never a button, because a repeated Enter could then decide. */
function Heading({ moveFocus, children }: { moveFocus: boolean; children: ReactNode }) {
  const heading = useRef<HTMLHeadingElement>(null);
  const moveFocusAtStart = useRef(moveFocus);
  useEffect(() => {
    if (moveFocusAtStart.current) {
      heading.current?.focus();
    }
  }, []);
  return (
    <h1 ref={heading} tabIndex={-1} className={styles.heading}>
      {children}
    </h1>
  );
}

function Loading({ moveFocus }: { moveFocus: boolean }) {
  return (
    <Frame busy>
      <Heading moveFocus={moveFocus}>Connect an app</Heading>
      <p role="status">Loading …</p>
    </Frame>
  );
}

interface QuestionProps {
  request: ConnectionRequest;
  deciding: "allow" | "refuse" | null;
  error: ApiError | null;
  moveFocus: boolean;
  onDecide: (allow: boolean) => void;
}

function Question({ request, deciding, error, moveFocus, onDecide }: QuestionProps) {
  const { isReady, ready } = useReady();
  const isDisabled = !isReady || deciding !== null;
  const decide = (allow: boolean) => {
    if (ready.current) {
      onDecide(allow);
    }
  };
  return (
    <Frame busy={deciding !== null}>
      <Heading moveFocus={moveFocus}>
        <span className={styles.lead}>An app asks for access to your diary. The access goes to </span>
        <span className={styles.host} dir="ltr">
          {request.host}
        </span>
      </Heading>
      {request.thisDevice && (
        <p className={styles.warning}>
          <WarningIcon />
          <span>
            <strong>This is a program on this device,</strong> and not a website. Any program here can ask like this.
          </span>
        </p>
      )}
      {request.name !== null && (
        <div>
          <p className="muted">The app calls itself</p>
          <p className={styles.name}>
            <bdi>{request.name}</bdi>
          </p>
          <p className="muted">This name is not proven. Every app can choose any name.</p>
        </div>
      )}
      <ul className={styles.facts}>
        <li>It can read, log, change and delete meals, and change products and targets.</li>
        <li>The access is valid for one year. You can revoke it at any time under Tokens.</li>
      </ul>
      <p>
        <strong>Only allow this if you have just started it in the app.</strong>
      </p>
      <div className={styles.decision}>
        <div role="alert" className={`${formStyles.region} ${formStyles.error}`}>
          {error && (
            <p>
              <ErrorMessage error={error} />
            </p>
          )}
        </div>
        <div className={styles.buttons}>
          <button type="button" aria-disabled={isDisabled} onClick={() => decide(false)}>
            {deciding === "refuse" ? "Refusing …" : "Refuse"}
          </button>
          <button type="button" className="primary" aria-disabled={isDisabled} onClick={() => decide(true)}>
            {deciding === "allow" ? "Allowing …" : "Allow"}
          </button>
        </div>
      </div>
    </Frame>
  );
}

/** False for a moment after the buttons appeared or the window came back to the front. The ref is known at once. */
function useReady(): { isReady: boolean; ready: RefObject<boolean> } {
  const [isReady, setIsReady] = useState(false);
  const ready = useRef(false);
  useEffect(() => {
    let timer: ReturnType<typeof setTimeout>;
    const wait = () => {
      clearTimeout(timer);
      timer = setTimeout(() => {
        ready.current = true;
        setIsReady(true);
      }, READY_AFTER_MS);
    };
    const restart = () => {
      ready.current = false;
      setIsReady(false);
      wait();
    };
    wait();
    window.addEventListener("focus", restart);
    document.addEventListener("visibilitychange", restart);
    return () => {
      ready.current = false;
      clearTimeout(timer);
      window.removeEventListener("focus", restart);
      document.removeEventListener("visibilitychange", restart);
    };
  }, []);
  return { isReady, ready };
}

/** Stays behind if the browser does not leave the page, or if the owner comes back to it. */
function Decided({ allowed, moveFocus }: { allowed: boolean; moveFocus: boolean }) {
  return (
    <Frame>
      <Heading moveFocus={moveFocus}>{allowed ? "You have allowed the access" : "You have refused the access"}</Heading>
      {allowed ? (
        <p>Continue in the app. If it is not connected, start again there.</p>
      ) : (
        <p>The app gets no access. You can close this page.</p>
      )}
    </Frame>
  );
}

function Ended({ moveFocus }: { moveFocus: boolean }) {
  return (
    <Frame>
      <Heading moveFocus={moveFocus}>There is nothing to decide</Heading>
      <p>This request does not exist, has expired, or was already decided. Start again in the app.</p>
    </Frame>
  );
}

function Unanswered({ reason, moveFocus }: { reason: "unreachable" | "server"; moveFocus: boolean }) {
  return (
    <Frame>
      <Heading moveFocus={moveFocus}>No clear answer came from the server</Heading>
      <p>
        {reason === "unreachable" ? "The connection to Sammich was lost." : "The server has a problem."} Nobody knows
        whether your decision was stored, and it is not sent again.
      </p>
      <p>The app has no access, because it did not get the answer. Start again in the app.</p>
    </Frame>
  );
}
