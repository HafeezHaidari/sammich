"use client";

import { type FormEvent, type RefObject, useEffect, useId, useRef, useState } from "react";
import type { Entry, EntryChanges } from "@/lib/api";
import { changesOfEdited, type EntryInput, inputOf } from "@/lib/entryForm";
import { isOtherTimezone } from "@/lib/format";
import { useSubmit } from "@/lib/useSubmit";
import { Dialog, type DialogHandle, Question } from "./Dialog";
import { Field, FormErrors, NumberField } from "./Field";
import styles from "./Form.module.css";

const LABELS = {
  amount: "Amount",
  eatenAt: "The time",
  "estimate.description": "Description",
  "estimate.kcal": "Energy",
  "estimate.protein": "Protein",
  "estimate.carbs": "Carbs",
  "estimate.fat": "Fat",
};

interface Props {
  /** Gets the focus if the button that opened the dialog is gone. */
  fallback: RefObject<HTMLElement | null>;
  /** The entry when the dialog was opened. */
  entry: Entry;
  /** The entry in the data of the screen, which can be newer. Missing if it is not there any more. */
  latest: Entry | undefined;
  /** Whether the data of the screen may be compared with. */
  isUpToDate: boolean;
  timezone: string;
  /** Both fail only if the dialog should stay open and show why. */
  onSave: (changes: EntryChanges) => Promise<void>;
  onDelete: () => Promise<void>;
  onClose: () => void;
}

/** The inputs keep their own text, so nothing that happens around the dialog can change it. */
export function EntryDialog(props: Props) {
  const { fallback, entry, latest, isUpToDate, timezone, onSave, onDelete, onClose } = props;
  const dialog = useRef<DialogHandle>(null);
  const form = useRef<HTMLFormElement>(null);
  const deleteButton = useRef<HTMLButtonElement>(null);
  /** Names of the fields the user has edited, also if they have their first value again. */
  const edited = useRef(new Set<string>());
  const [initial] = useState(() => inputOf(entry, timezone));
  const [asking, setAsking] = useState(false);
  const { busy, fields, other, error, run, reject, reset, running } = useSubmit(form, LABELS);
  const timeErrorId = useId();
  const wasAsking = useRef(false);

  useEffect(() => {
    if (!asking && wasAsking.current) {
      deleteButton.current?.focus();
    }
    wasAsking.current = asking;
  }, [asking]);

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (running.current) {
      return;
    }
    const data = new FormData(event.currentTarget);
    const input: Partial<EntryInput> = Object.fromEntries(
      [...edited.current].map((name) => [name.replace("estimate.", ""), String(data.get(name) ?? "")]),
    );
    const { changes, errors } = changesOfEdited(latest, entry, timezone, input, isUpToDate);
    if (Object.keys(errors).length > 0) {
      reject(errors);
      return;
    }
    if (Object.keys(changes).length === 0) {
      dialog.current?.close();
      return;
    }
    if (await run(() => onSave(changes))) {
      dialog.current?.close();
    }
  }

  async function remove() {
    if (await run(onDelete)) {
      dialog.current?.close();
    }
  }

  function ask(next: boolean) {
    if (!running.current) {
      reset();
      setAsking(next);
    }
  }

  return (
    <Dialog ref={dialog} title={entry.name} fallback={fallback} running={running} onClose={onClose}>
      {/* POST and no history, so that the browser never keeps the values. Hidden while asking, so that they stay. */}
      <form
        ref={form}
        className={styles.form}
        method="post"
        autoComplete="off"
        noValidate
        hidden={asking}
        // Unlike "onChange", React also calls this if the same value was pasted.
        onInput={(event) => edited.current.add((event.target as HTMLInputElement).name)}
        onSubmit={save}
      >
        {entry.amount !== null ? (
          <NumberField
            label={`Amount in ${entry.basis === "ML" ? "ml" : "g"}`}
            name="amount"
            defaultValue={initial.amount}
            error={fields.amount}
          />
        ) : (
          <>
            <Field
              label="Description"
              name="estimate.description"
              type="text"
              defaultValue={initial.description}
              error={fields["estimate.description"]}
            />
            <div className={styles.columns}>
              <NumberField
                label="Energy in kcal"
                name="estimate.kcal"
                defaultValue={initial.kcal}
                error={fields["estimate.kcal"]}
              />
              <NumberField
                label="Protein in g"
                name="estimate.protein"
                defaultValue={initial.protein}
                error={fields["estimate.protein"]}
              />
              <NumberField
                label="Carbs in g"
                name="estimate.carbs"
                defaultValue={initial.carbs}
                error={fields["estimate.carbs"]}
              />
              <NumberField
                label="Fat in g"
                name="estimate.fat"
                defaultValue={initial.fat}
                error={fields["estimate.fat"]}
              />
            </div>
          </>
        )}
        <div className={styles.field}>
          <div className={styles.columns}>
            {(["date", "time"] as const).map((type) => (
              <Field
                key={type}
                label={type === "date" ? "Date" : "Time"}
                name={type}
                type={type}
                defaultValue={initial[type]}
                aria-invalid={fields.eatenAt !== undefined}
                aria-describedby={timeErrorId}
              />
            ))}
          </div>
          <div id={timeErrorId}>
            {isOtherTimezone(timezone, entry.eatenAt) && <p className={styles.hint}>In the timezone {timezone}</p>}
            {fields.eatenAt !== undefined && <p className={styles.error}>{fields.eatenAt}</p>}
          </div>
        </div>
        <div>
          {/* While asking, the errors belong to the question. */}
          {!asking && <FormErrors other={other} error={error} />}
          <div className={styles.buttons}>
            <button className="primary" type="submit" aria-disabled={busy}>
              {busy ? "Saving …" : "Save"}
            </button>
            <button type="button" aria-disabled={busy} onClick={() => !running.current && dialog.current?.close()}>
              Cancel
            </button>
          </div>
        </div>
        <div className={styles.buttons}>
          <button ref={deleteButton} className="danger" type="button" aria-disabled={busy} onClick={() => ask(true)}>
            Delete entry
          </button>
        </div>
      </form>
      {asking && (
        <Question
          text="Delete this entry? This cannot be undone."
          confirm="Yes, delete"
          cancel="Keep entry"
          busy={busy}
          errors={<FormErrors other={other} error={error} />}
          onConfirm={remove}
          onCancel={() => ask(false)}
        />
      )}
    </Dialog>
  );
}
