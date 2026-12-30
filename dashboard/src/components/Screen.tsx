"use client";

import { type ReactNode, type RefObject, useEffect, useRef } from "react";
import type { ApiError } from "@/lib/api";
import { ErrorMessage } from "./ErrorMessage";
import styles from "./Screen.module.css";

const LINKS = [
  { page: "today", href: "/", text: "Today" },
  { page: "targets", href: "/targets", text: "Targets" },
  { page: "tokens", href: "/tokens", text: "Tokens" },
] as const;

interface Props {
  page: (typeof LINKS)[number]["page"];
  /** Gets the focus when the control that had it is gone. */
  heading: RefObject<HTMLHeadingElement | null>;
  /** After logging in, the focused form is gone, so the focus needs a new place. */
  focusHeading: boolean;
  subtitle?: ReactNode;
  /** Follows the links to all pages. */
  actions?: ReactNode;
  loading: boolean;
  hasData: boolean;
  /** Why the last refresh failed. */
  error: ApiError | null;
  /** Follows the error if there is still older data on the screen. */
  oldDataText: string;
  /** The result of what the user did. */
  notice?: string | null;
  /** Other errors, for example of logging out. */
  alert?: ReactNode;
  onRetry: () => void;
  children: ReactNode;
}

/** The frame of every page behind the login: heading, links, messages, and the button to try again. */
export function Screen(props: Props) {
  const { page, heading, focusHeading, subtitle, actions, loading, hasData, error, oldDataText } = props;
  const { notice, alert, onRetry, children } = props;
  const messages = useRef<HTMLDivElement>(null);
  const retried = useRef(false);

  useEffect(() => {
    if (focusHeading) {
      heading.current?.focus();
    }
  }, [focusHeading, heading]);

  // The button to try again disappears when it worked.
  useEffect(() => {
    if (error === null && retried.current) {
      retried.current = false;
      heading.current?.focus();
    }
  }, [error, heading]);

  // The user may have scrolled down to what was changed, and it still shows the old values there.
  useEffect(() => {
    if (error && notice) {
      messages.current?.scrollIntoView({ block: "nearest" });
    }
  }, [error, notice]);

  return (
    <main className={styles.page} aria-busy={loading}>
      <header className={styles.header}>
        <div>
          <h1 ref={heading} tabIndex={-1}>
            {LINKS.find((link) => link.page === page)?.text}
          </h1>
          {subtitle}
        </div>
        <nav className={styles.actions} aria-label="Pages">
          {/* Normal links, because each page has its own Content Security Policy. */}
          {LINKS.map((link) => (
            <a key={link.page} className="button" href={link.href} aria-current={link.page === page ? "page" : undefined}>
              {link.text}
            </a>
          ))}
          {actions}
        </nav>
      </header>

      <div ref={messages} className={styles.messages}>
        <div role="status">{notice && <p className={styles.notice}>{notice}</p>}</div>
        <div role="alert">
          {alert && <p className={styles.message}>{alert}</p>}
          {error && (
            <p className={styles.message}>
              <ErrorMessage error={error} />
              {hasData && ` ${oldDataText}`}
            </p>
          )}
        </div>
        {error && (
          <button
            type="button"
            className={styles.retry}
            aria-disabled={loading}
            onClick={() => {
              retried.current = true;
              onRetry();
            }}
          >
            {loading ? "Trying again …" : "Try again"}
          </button>
        )}
      </div>

      {!hasData && !error && <p role="status">Loading …</p>}
      {children}
    </main>
  );
}
