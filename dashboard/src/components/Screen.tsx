"use client";

import { type ReactNode, type RefObject, useEffect, useRef } from "react";
import type { ApiError } from "@/lib/api";
import { Brand } from "./Brand";
import { ErrorMessage } from "./ErrorMessage";
import { HistoryIcon, TargetsIcon, TodayIcon, TokensIcon, WarningIcon } from "./Icons";
import styles from "./Screen.module.css";

const LINKS = [
  { page: "today", href: "/", text: "Today", Icon: TodayIcon },
  { page: "history", href: "/history", text: "History", Icon: HistoryIcon },
  { page: "targets", href: "/targets", text: "Targets", Icon: TargetsIcon },
  { page: "tokens", href: "/tokens", text: "Tokens", Icon: TokensIcon },
] as const;

interface Props {
  page: (typeof LINKS)[number]["page"];
  /** Gets the focus when the control that had it is gone. */
  heading: RefObject<HTMLHeadingElement | null>;
  /** After logging in, the focused form is gone, so the focus needs a new place. */
  focusHeading: boolean;
  /** The text of the heading. Without it, the name of the page. */
  title?: string;
  /** Above the heading. Its space is kept while it is null. */
  subtitle?: ReactNode;
  /** Follows the links to all pages in the bar. */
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

/** The frame of every page behind the login: the bar with the links, heading, messages, and the button to try again. */
export function Screen(props: Props) {
  const { page, heading, focusHeading, title, subtitle, actions, loading, hasData, error, oldDataText } = props;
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
    <>
      <header className={styles.bar}>
        <div className={styles.inner}>
          <Brand />
          <nav className={styles.nav} aria-label="Pages">
            {/* Normal links, because each page has its own Content Security Policy. */}
            {LINKS.map(({ Icon, ...link }) => (
              <a key={link.page} href={link.href} aria-current={link.page === page ? "page" : undefined}>
                <Icon />
                {link.text}
              </a>
            ))}
          </nav>
          {actions && <div className={styles.actions}>{actions}</div>}
        </div>
      </header>
      <main
        className={styles.page}
        aria-busy={loading}
        // Safari ignores "scroll-margin" for the Tab key and would leave the control below the navigation. Only for the
        // keyboard, because scrolling between pressing and releasing a button would lose the click.
        onFocus={({ target }) => {
          if (target.matches(":focus-visible")) {
            target.scrollIntoView({ block: "nearest" });
            stayInViewWithFonts(target);
          }
        }}
      >
        <div>
          {subtitle !== undefined && <p className={styles.subtitle}>{subtitle}</p>}
          <h1 ref={heading} tabIndex={-1}>
            {title ?? LINKS.find((link) => link.page === page)?.text}
          </h1>
        </div>

        <div ref={messages} className={styles.messages}>
          <div role="status">{notice && <p className={styles.notice}>{notice}</p>}</div>
          <div role="alert">
            {alert && <Message>{alert}</Message>}
            {error && (
              <Message>
                <ErrorMessage error={error} />
                {hasData && ` ${oldDataText}`}
              </Message>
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

        {!hasData && !error && <p role="status" className="card">Loading …</p>}
        {children}
      </main>
    </>
  );
}

/** A font that arrives later makes the texts above longer, and would push the control below the navigation. */
function stayInViewWithFonts(control: Element) {
  if (document.fonts.status === "loading") {
    void document.fonts.ready.then(() => {
      if (document.activeElement === control) {
        control.scrollIntoView({ block: "nearest" });
      }
    });
  }
}

function Message({ children }: { children: ReactNode }) {
  return (
    <p className={styles.message}>
      <WarningIcon />
      <span>{children}</span>
    </p>
  );
}
