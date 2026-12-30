"use client";

import { type FormEvent, useId, useRef, useState } from "react";
import type { SavedTargets, TargetHistory } from "@/lib/api";
import { formatDate } from "@/lib/format";
import {
  hasNoValue,
  inputOfTargets,
  isUnchanged,
  readTargets,
  type TargetsChange,
  type TargetsInput,
} from "@/lib/targetsForm";
import { useSubmit } from "@/lib/useSubmit";
import { Dialog, type DialogHandle, Question } from "./Dialog";
import { Field, FormErrors, NumberField } from "./Field";
import formStyles from "./Form.module.css";
import styles from "./TargetsPage.module.css";

const LABELS = { kcal: "Energy", protein: "Protein", carbs: "Carbs", fat: "Fat", effectiveFrom: "The start date" };

interface Props {
  targets: TargetHistory;
  onSave: (targets: TargetsChange) => Promise<SavedTargets>;
}

export function TargetsForm({ targets, onSave }: Props) {
  /** What the user typed. Null as long as the form shows the targets of today. */
  const [typed, setTyped] = useState<TargetsInput | null>(null);
  /** The last result, with what was typed for it and the targets that were on the screen before. */
  const [saved, setSaved] = useState<{ input: TargetsInput; before: TargetHistory; result: SavedTargets } | null>(null);
  /** Known at once, unlike `saved`, which changes with the next render. */
  const storedInput = useRef<TargetsInput | null>(null);
  const [nothingChanged, setNothingChanged] = useState(false);
  const [removing, setRemoving] = useState<TargetsChange | null>(null);
  const form = useRef<HTMLFormElement>(null);
  const button = useRef<HTMLButtonElement>(null);
  const dialog = useRef<DialogHandle>(null);
  const startId = useId();
  const { busy, fields, other, error, run, reject, reset, running } = useSubmit(form, LABELS);

  // What was saved stays in the form until the new targets have arrived. If that fails, the old ones would mislead.
  const isStored = saved !== null && typed === saved.input;
  const input = (isStored && targets !== saved.before ? null : typed) ?? inputOfTargets(targets.current);

  function set(change: Partial<TargetsInput>) {
    setNothingChanged(false);
    setTyped({ ...input, ...change });
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    // The others are a double click or a repeated Enter with a fast server.
    if (running.current || isStored || storedInput.current === input) {
      return;
    }
    const { targets: change, errors } = readTargets(input);
    if (Object.keys(errors).length > 0) {
      reject(errors);
    } else if (isUnchanged(change, targets.current)) {
      reset();
      setNothingChanged(true);
    } else if (hasNoValue(change)) {
      reset();
      // Safari does not focus a clicked button, so the focus could not return to it.
      button.current?.focus();
      setRemoving(change);
    } else {
      void send(change);
    }
  }

  async function send(change: TargetsChange) {
    await run(async () => {
      const result = await onSave(change);
      storedInput.current = input;
      setSaved({ input, before: targets, result });
    });
  }

  const hasError = error !== null || other.length > 0 || Object.keys(fields).length > 0;
  const start = removing?.effectiveFrom === undefined ? "today" : formatDate(removing.effectiveFrom);

  return (
    <section className={styles.card} aria-labelledby="change">
      <h2 id="change">Change targets</h2>
      <form ref={form} className={formStyles.form} method="post" autoComplete="off" noValidate onSubmit={submit}>
        <p className={formStyles.hint}>An empty field means no target.</p>
        <div className={formStyles.columns}>
          <NumberField
            label="Energy in kcal"
            name="kcal"
            value={input.kcal}
            onChange={(event) => set({ kcal: event.target.value })}
            error={fields.kcal}
          />
          <NumberField
            label="Protein in g"
            name="protein"
            value={input.protein}
            onChange={(event) => set({ protein: event.target.value })}
            error={fields.protein}
          />
          <NumberField
            label="Carbs in g"
            name="carbs"
            value={input.carbs}
            onChange={(event) => set({ carbs: event.target.value })}
            error={fields.carbs}
          />
          <NumberField
            label="Fat in g"
            name="fat"
            value={input.fat}
            onChange={(event) => set({ fat: event.target.value })}
            error={fields.fat}
          />
        </div>
        <div className={formStyles.field}>
          <label htmlFor={startId}>Start</label>
          <select
            id={startId}
            className={formStyles.input}
            value={input.start}
            onChange={(event) => set({ start: event.target.value === "later" ? "later" : "today" })}
          >
            <option value="today">Today</option>
            <option value="later">On a later date</option>
          </select>
        </div>
        {input.start === "later" && (
          <Field
            label="Start date"
            name="effectiveFrom"
            type="date"
            value={input.date}
            onChange={(event) => set({ date: event.target.value })}
            error={fields.effectiveFrom}
          />
        )}
        <div>
          <div role="status" className={formStyles.region}>
            {/* Next to an error, it would look as if the new values were saved. */}
            {saved && !hasError && <Saved result={saved.result} />}
            {nothingChanged && <p>Nothing was changed.</p>}
          </div>
          <FormErrors other={other} error={error} />
          <div className={formStyles.buttons}>
            <button ref={button} className="primary" type="submit" aria-disabled={busy}>
              {busy ? "Saving …" : "Save targets"}
            </button>
          </div>
        </div>
      </form>
      {removing && (
        <Dialog ref={dialog} title="Remove all targets?" fallback={button} onClose={() => setRemoving(null)}>
          <Question
            text={`All four fields are empty, so there will be no targets from ${start} on. Upcoming targets stay.`}
            confirm="Yes, remove"
            cancel="Cancel"
            onConfirm={() => {
              // Closed first, so that an error in the form can get the focus.
              dialog.current?.close();
              void send(removing);
            }}
            onCancel={() => dialog.current?.close()}
          />
        </Dialog>
      )}
    </section>
  );
}

/** Stays until the next attempt to save. */
function Saved({ result: { targets, warnings } }: { result: SavedTargets }) {
  const date = formatDate(targets.effectiveFrom);
  return (
    <div className={warnings.length > 0 ? `${styles.saved} ${styles.warning}` : styles.saved}>
      <p>
        {hasNoValue(targets)
          ? `The targets were removed. None apply from ${date} on.`
          : `The targets were saved. They apply from ${date} on.`}
      </p>
      {warnings.map(({ code, message }) => (
        <p key={code}>{message}</p>
      ))}
    </div>
  );
}
