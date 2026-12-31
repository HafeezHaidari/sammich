"use client";

import { type ReactNode, useRef, useState } from "react";
import { ApiError, deleteEntry, editEntry, type Entry, type EntryChanges } from "@/lib/api";
import { formatDate, formatTime } from "@/lib/format";
import type { LoadedDay } from "@/lib/useToday";
import { DataTime } from "./DataTime";
import styles from "./DayScreen.module.css";
import { Entries } from "./Entries";
import { EntryDialog } from "./EntryDialog";
import { DailyStack } from "./Nutrients";
import { Screen } from "./Screen";

interface Props {
  page: "today" | "history";
  loaded: LoadedDay;
  /** After logging in, the focused form is gone, so the focus needs a new place. */
  focusHeading: boolean;
  /** The text of the heading. Without it, the name of the page. */
  title?: string;
  subtitle: ReactNode;
  /** Follows the links to all pages in the bar. */
  actions?: ReactNode;
  /** Errors that have nothing to do with the day. */
  alert?: ReactNode;
  /** Before the user loads the day again. */
  onRefresh?: () => void;
  /** Links to other days. Only shown with the day. */
  links?: ReactNode;
}

/** A day with its entries, which can be changed and deleted. Used for today and for every other day. */
export function DayScreen(props: Props) {
  const { page, loaded, focusHeading, title, subtitle, actions, alert, onRefresh, links } = props;
  const { day, error, loading, isUpToDate, refresh, refreshIfOld, change } = loaded;
  const [notice, setNotice] = useState<{ text: string; isSaved: boolean } | null>(null);
  // Next to the day and not inside of it, so that no refresh can close the dialog.
  const [editing, setEditing] = useState<{ entry: Entry; timezone: string } | null>(null);
  const heading = useRef<HTMLHeadingElement>(null);
  /** Whether the button that opened the dialog disappears with the next answer. */
  const entryIsGone = useRef(false);

  function refreshNow() {
    onRefresh?.();
    setNotice(null);
    refresh();
  }

  function edit(entry: Entry) {
    if (day) {
      setNotice(null);
      entryIsGone.current = false;
      setEditing({ entry, timezone: day.timezone });
    }
  }

  /** @param send returns what to say, and whether the entry is not on this day any more */
  async function write(send: () => Promise<{ text: string; isGone: boolean }>) {
    try {
      const { text, isGone } = await change(send);
      entryIsGone.current = isGone;
      setNotice({ text, isSaved: true });
    } catch (failure) {
      if (!(failure instanceof ApiError && failure.kind === "notFound")) {
        throw failure;
      }
      entryIsGone.current = true;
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
    if (entryIsGone.current) {
      heading.current?.focus();
    }
    // Nobody may know whether the change was stored.
    refreshIfOld();
  }

  const time = day && formatTime(day.updatedAt, day.timezone);
  const isToday = page === "today";

  return (
    <>
      <Screen
        page={page}
        heading={heading}
        focusHeading={focusHeading}
        title={title}
        subtitle={subtitle}
        actions={actions}
        loading={loading}
        hasData={day !== null}
        error={error}
        oldDataText={`${notice?.isSaved ? "Your change was saved, but you" : "You"} see old data from ${time}.`}
        notice={notice?.text}
        alert={alert}
        onRetry={refreshNow}
      >
        {day && (
          <>
            {links}
            {!day.targetsSet &&
              (isToday ? (
                <div className={`card ${styles.noTargets}`}>
                  <p>No targets are set. Set them yourself, or ask your AI app to suggest some.</p>
                  <a className="button" href="/targets">
                    Set targets
                  </a>
                </div>
              ) : (
                // Targets never start before today, so there is nothing to set.
                <p className="card">There are no targets for this day.</p>
              ))}
            <DailyStack day={day} />
            <Entries
              day={day}
              heading={isToday ? "Today's meals" : "Meals"}
              emptyText={isToday ? "Nothing is logged for today yet." : "Nothing is logged for this day."}
              onEdit={edit}
            />
            <DataTime data={day} isOld={error !== null} loading={loading} onRefresh={refreshNow} />
          </>
        )}
      </Screen>
      {editing && (
        <EntryDialog
          fallback={heading}
          entry={editing.entry}
          latest={day?.entries.find(({ id }) => id === editing.entry.id)}
          isUpToDate={isUpToDate}
          timezone={editing.timezone}
          onSave={(changes) => save(editing.entry.id, changes)}
          onDelete={() => remove(editing.entry.id)}
          onClose={onDialogClosed}
        />
      )}
    </>
  );
}
