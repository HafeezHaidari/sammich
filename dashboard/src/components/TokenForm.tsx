"use client";

import { type FormEvent, type ReactNode, type RefObject, useId, useRef } from "react";
import type { AccessToken, ClientKind } from "@/lib/api";
import { useSubmit } from "@/lib/useSubmit";
import { Field, FormErrors } from "./Field";
import formStyles from "./Form.module.css";
import styles from "./TokensPage.module.css";

export const KIND_NAMES: Record<AccessToken["kind"], string> = {
  WIDGET: "Widget",
  SHORTCUT: "Shortcut",
  ASSISTANT: "AI app",
  SESSION: "Login to the dashboard",
};

/** As in the table of endpoints in docs/ARCHITECTURE.md. The one that may do the least comes first and is selected. */
const KINDS: { kind: ClientKind; allows: string }[] = [
  { kind: "WIDGET", allows: "Can only read the summary of today." },
  { kind: "SHORTCUT", allows: "Can read the summary of today, search products and log meals. Cannot change or delete anything." },
  { kind: "ASSISTANT", allows: "Can read, log, change and delete meals, and change products and targets." },
];

const LABELS = { kind: "Kind", label: "Label" };

interface Props {
  button: RefObject<HTMLButtonElement | null>;
  /** Returns whether a token was created. If not, the input stays. */
  onCreate: (kind: ClientKind, label: string) => Promise<boolean>;
  /** What happened to the last attempt, above the button. */
  children: ReactNode;
}

export function TokenForm({ button, onCreate, children }: Props) {
  const form = useRef<HTMLFormElement>(null);
  const { busy, fields, other, error, run, running } = useSubmit(form, LABELS);
  const id = useId();

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (running.current) {
      return;
    }
    const data = new FormData(event.currentTarget);
    const kind = KINDS.find((candidate) => candidate.kind === data.get("kind"))?.kind ?? "WIDGET";
    await run(async () => {
      if (await onCreate(kind, String(data.get("label") ?? ""))) {
        form.current?.reset();
      }
    });
  }

  return (
    <section className={`card ${styles.card}`} aria-labelledby="create">
      <h2 id="create">Create a token</h2>
      <form ref={form} className={formStyles.form} method="post" autoComplete="off" noValidate onSubmit={submit}>
        <fieldset className={styles.kinds}>
          <legend>What is it for?</legend>
          {KINDS.map(({ kind, allows }, index) => (
            <div key={kind} className={styles.kind}>
              <input
                type="radio"
                id={`${id}-${kind}`}
                name="kind"
                value={kind}
                defaultChecked={index === 0}
                aria-describedby={`${id}-${kind}-allows`}
              />
              <div>
                <label htmlFor={`${id}-${kind}`}>{KIND_NAMES[kind]}</label>
                <p id={`${id}-${kind}-allows`} className={formStyles.hint}>
                  {allows}
                </p>
              </div>
            </div>
          ))}
        </fieldset>
        <Field label="Label" name="label" type="text" dir="auto" error={fields.label} />
        <p className={formStyles.hint}>
          The label helps you to find the token when you want to revoke it, for example “iPhone widget”.
        </p>
        <div>
          <FormErrors other={other} error={error} />
          {children}
          <div className={formStyles.buttons}>
            <button
              ref={button}
              className="primary"
              type="submit"
              aria-disabled={busy}
              onClick={(event) => {
                // The second click of a double click can come after a fast answer.
                if (event.detail > 1) {
                  event.preventDefault();
                }
              }}
            >
              {busy ? "Creating …" : "Create token"}
            </button>
          </div>
        </div>
      </form>
    </section>
  );
}
