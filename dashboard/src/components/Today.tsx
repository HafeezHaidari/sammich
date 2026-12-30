"use client";

import { useRef, useState } from "react";
import { ApiError, deleteEntry, editEntry, type Entry, type EntryChanges, logOut } from "@/lib/api";
import { formatDate, formatTime, isOtherTimezone } from "@/lib/format";
import { useToday } from "@/lib/useToday";
import { Entries } from "./Entries";
import { EntryDialog } from "./EntryDialog";
import { ErrorMessage } from "./ErrorMessage";
import { Energy, Macro } from "./Nutrients";
import { Screen } from "./Screen";
import styles from "./Today.module.css";

export interface PageProps {
  /** After logging in, the focused form is gone, so the focus needs a new place. */
  focusHeading: boolean;
  onUnauthorized: (dataWasShown: boolean) => void;
  onLoggedOut: () => void;
}

export function Today({ focusHeading, onUnauthorized, onLoggedOut }: PageProps) {
  const { day, error, loading, refresh, change, pause, resume } = useToday(onUnauthorized);
  const [logoutError, setLogoutError] = useState<ApiError | null>(null);
  const [notice, setNotice] = useState<{ text: string; isSaved: boolean } | null>(null);
  // Next to the day and not inside of it, so that no refresh can close the dialog.
  const [editing, setEditing] = useState<{ entry: Entry; timezone: string } | null>(null);
  const loggingOut = useRef(false);
  const heading = useRef<HTMLHeadingElement>(null);
  /** What to do when the dialog closes. */
  const afterClose = useRef({ entryIsGone: false, resultIsUnknown: false });

  function refreshNow() {
    setLogoutError(null);
    setNotice(null);
    refresh();
  }

  function edit(entry: Entry) {
    if (day) {
      setNotice(null);
      afterClose.current = { entryIsGone: false, resultIsUnknown: false };
      setEditing({ entry, timezone: day.timezone });
    }
  }

  /** @param send returns what to say, and whether the entry is not on this day any more */
  async function write(send: () => Promise<{ text: string; isGone: boolean }>) {
    try {
      const { text, isGone } = await change(send);
      afterClose.current = { entryIsGone: isGone, resultIsUnknown: false };
      setNotice({ text, isSaved: true });
    } catch (failure) {
      const kind = failure instanceof ApiError ? failure.kind : "server";
      if (kind !== "notFound") {
        afterClose.current.resultIsUnknown ||= kind === "server" || kind === "unreachable";
        throw failure;
      }
      afterClose.current = { entryIsGone: true, resultIsUnknown: false };
      setNotice({ text: "This entry no longer exists. It was already deleted.", isSaved: false });
      refresh();
    }
  }

  function save(id: string, changes: EntryChanges) {
    return write(async () => {
      const { day: itsDay } = await editEntry(id, changes);
      const isGone = itsDay.date !== day?.date;
      return {
        text: isGone ? `The entry was changed. It is now on ${formatDate(itsDay.date)}.` : "The entry was changed.",
        isGone,
      };
    });
  }

  function remove(id: string) {
    return write(async () => {
      await deleteEntry(id);
      return { text: "The entry was deleted.", isGone: true };
    });
  }

  function onDialogClosed() {
    setEditing(null);
    const { entryIsGone, resultIsUnknown } = afterClose.current;
    // The button that opened the dialog has the focus, but disappears with the next answer.
    if (entryIsGone) {
      heading.current?.focus();
    }
    if (resultIsUnknown) {
      refresh();
    }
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
    <>
      <Screen
        title="Today"
        heading={heading}
        focusHeading={focusHeading}
        subtitle={day && <time dateTime={day.date}>{formatDate(day.date)}</time>}
        actions={
          <>
            {/* A normal link, because each page has its own Content Security Policy. */}
            <a className="button" href="/targets">
              Targets
            </a>
            <button type="button" onClick={endSession}>
              Log out
            </button>
          </>
        }
        loading={loading}
        hasData={day !== null}
        error={error}
        oldDataText={`${notice?.isSaved ? "Your change was saved, but you" : "You"} see old data from ${time}.`}
        notice={notice?.text}
        alert={
          logoutError && (
            <>
              <strong>You are still logged in.</strong> <ErrorMessage error={logoutError} />
            </>
          )
        }
        onRetry={refreshNow}
      >
        {day && (
          <>
            <div className={styles.columns}>
              <div className={styles.values}>
                {!day.targetsSet && (
                  <div className={styles.card}>
                    <p>No targets are set. Set them yourself, or ask Claude to suggest some.</p>
                    <a className="button" href="/targets">
                      Set targets
                    </a>
                  </div>
                )}
                <Energy kcal={day.kcal} />
                <section className={styles.card} aria-label="Macronutrients">
                  <Macro name="Protein" value={day.protein} />
                  <Macro name="Carbs" value={day.carbs} />
                  <Macro name="Fat" value={day.fat} />
                </section>
              </div>
              <Entries day={day} onEdit={edit} />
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
      </Screen>
      {editing && (
        <EntryDialog
          fallback={heading}
          entry={editing.entry}
          timezone={editing.timezone}
          onSave={(changes) => save(editing.entry.id, changes)}
          onDelete={() => remove(editing.entry.id)}
          onClose={onDialogClosed}
        />
      )}
    </>
  );
}
