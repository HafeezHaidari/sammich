"use client";

import { type FormEvent, useEffect, useRef, useState } from "react";
import { ApiError, logIn } from "@/lib/api";
import { ErrorMessage } from "./ErrorMessage";
import styles from "./Login.module.css";

interface Props {
  note: string | null;
  onLoggedIn: () => void;
}

export function Login({ note, onLoggedIn }: Props) {
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);
  const input = useRef<HTMLInputElement>(null);

  useEffect(() => input.current?.focus(), []);

  // The password stays in the input and never becomes state.
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy || !input.current) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await logIn(input.current.value);
      onLoggedIn();
    } catch (failure) {
      setError(failure instanceof ApiError ? failure : new ApiError("server"));
      setBusy(false);
      input.current?.select();
    }
  }

  // The server answers 400 to a password of spaces only.
  const wrongPassword = error?.status === 401 || error?.status === 400;

  return (
    <main className="narrow">
      <h1>Log in to Sammich</h1>
      {note !== null && <p role="status">{note}</p>}
      {/* POST, so that the password could not get into the address even without the script. */}
      <form className={styles.form} method="post" onSubmit={submit}>
        {/* Password managers store a password together with a name. */}
        <input type="text" name="username" autoComplete="username" value="Sammich" readOnly hidden />
        <label htmlFor="password">Owner password</label>
        <input
          ref={input}
          className={styles.input}
          id="password"
          name="password"
          type="password"
          autoComplete="current-password"
          required
          aria-invalid={wrongPassword}
          aria-describedby="login-error"
        />
        <div id="login-error" role="alert" className={styles.error}>
          {error !== null && (wrongPassword ? "The password is wrong." : <ErrorMessage error={error} />)}
        </div>
        <button className="primary" type="submit" aria-disabled={busy}>
          {busy ? "Logging in …" : "Log in"}
        </button>
      </form>
    </main>
  );
}
