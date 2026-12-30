import { type InputHTMLAttributes, useId } from "react";
import { type ApiError } from "@/lib/api";
import { ErrorMessage } from "./ErrorMessage";
import styles from "./Form.module.css";

interface Props extends InputHTMLAttributes<HTMLInputElement> {
  label: string;
  error?: string;
}

/** A labelled input with its error. */
export function Field({ label, error, ...input }: Props) {
  const id = useId();
  return (
    <div className={styles.field}>
      <label htmlFor={id}>{label}</label>
      <input
        id={id}
        className={styles.input}
        aria-invalid={error !== undefined}
        aria-describedby={error === undefined ? undefined : `${id}-error`}
        {...input}
      />
      {error !== undefined && (
        <p id={`${id}-error`} className={styles.error}>
          {error}
        </p>
      )}
    </div>
  );
}

/** A text field, because browsers refuse a comma or a point in number fields, depending on their language. */
export function NumberField(props: Props) {
  return <Field type="text" inputMode="decimal" {...props} />;
}

/** Errors that belong to no field. Place it above the buttons. */
export function FormErrors({ other, error }: { other: string[]; error: ApiError | null }) {
  return (
    <div role="alert" className={`${styles.region} ${styles.error}`}>
      {other.map((text) => (
        <p key={text}>{text}</p>
      ))}
      {error && (
        <p>
          <ErrorMessage error={error} />
        </p>
      )}
    </div>
  );
}
