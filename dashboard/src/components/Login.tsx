"use client";

import { type FormEvent, useEffect, useRef, useState } from "react";
import { flushSync } from "react-dom";
import { ApiError, logIn } from "@/lib/api";
import { Brand } from "./Brand";
import { ErrorMessage } from "./ErrorMessage";
import formStyles from "./Form.module.css";
import { ArrowIcon, CaloriesIcon, CarbsIcon, EyeIcon, FatIcon, LockIcon, ProteinIcon } from "./Icons";
import styles from "./Login.module.css";

interface Props {
  note: string | null;
  /** Whether an app has sent the owner here, who then needs to know why the login appears. */
  isForApp?: boolean;
  onLoggedIn: () => void;
}

export function Login({ note, isForApp = false, onLoggedIn }: Props) {
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);
  const [isShown, setIsShown] = useState(false);
  const input = useRef<HTMLInputElement>(null);

  useEffect(() => input.current?.focus(), []);

  // The password stays in the input and never becomes state.
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy || !input.current) {
      return;
    }
    setBusy(true);
    setIsShown(false);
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

  function toggle() {
    const field = input.current;
    if (!field) {
      return;
    }
    // Some browsers move the cursor when the type changes.
    const { selectionStart, selectionEnd } = field;
    flushSync(() => setIsShown(!isShown));
    if (document.activeElement === field) {
      field.setSelectionRange(selectionStart, selectionEnd);
    }
  }

  // The server answers 400 to a password of spaces only.
  const wrongPassword = error?.status === 401 || error?.status === 400;

  return (
    <main className={styles.page}>
      <Showcase />
      <div className={styles.panel}>
        <header className={styles.header}>
          <div className={styles.tile} />
          <div className={styles.small}>
            <Brand plain />
          </div>
          <h1>{isForApp ? "An app asks for access" : "Welcome back"}</h1>
          <p className="muted">{isForApp ? "Log in to Sammich to decide about it" : "Log in to Sammich"}</p>
        </header>
        <div className={`card ${styles.box}`}>
          {note !== null && <p role="status">{note}</p>}
          {/* POST, so that the password could not get into the address even without the script. */}
          <form className={formStyles.form} method="post" onSubmit={submit}>
            {/* Password managers store a password together with a name. */}
            <input type="text" name="username" autoComplete="username" value="Sammich" readOnly hidden />
            <div className={formStyles.field}>
              <label htmlFor="password">Owner password</label>
              <div className={styles.password}>
                {/* Without help for spelling, because some browsers send visible text to a server for it. */}
                <input
                  ref={input}
                  className={formStyles.input}
                  id="password"
                  name="password"
                  type={isShown ? "text" : "password"}
                  autoComplete="current-password"
                  autoCapitalize="none"
                  autoCorrect="off"
                  spellCheck={false}
                  required
                  aria-invalid={wrongPassword}
                  aria-describedby="login-error"
                />
                <LockIcon className={styles.lock} />
                <button
                  type="button"
                  className={styles.show}
                  aria-label={isShown ? "Hide password" : "Show password"}
                  // A click leaves the focus where it is, so that the keyboard of a phone stays open.
                  onMouseDown={(event) => event.preventDefault()}
                  onClick={toggle}
                >
                  <EyeIcon crossed={isShown} />
                </button>
              </div>
            </div>
            <div>
              <div id="login-error" role="alert" className={`${formStyles.region} ${formStyles.error}`}>
                {error !== null && (wrongPassword ? "The password is wrong." : <ErrorMessage error={error} />)}
              </div>
              <button className="primary" type="submit" aria-disabled={busy}>
                {busy ? "Logging in …" : "Log in"}
                <ArrowIcon className={styles.arrow} />
              </button>
            </div>
          </form>
        </div>
      </div>
    </main>
  );
}

/** What Sammich is, next to the form on a large screen. */
function Showcase() {
  return (
    <div className={styles.showcase}>
      <Brand />
      <div className={styles.picture} />
      <div>
        <p className={styles.claim}>Stack your day in clean, balanced layers.</p>
        <p className={styles.explanation}>Track your calories, protein, carbs and fat in one calm place.</p>
      </div>
      <ul className={styles.chips}>
        <li className="chip">
          <CaloriesIcon className={styles.calories} />
          Calories
        </li>
        <li className="chip">
          <ProteinIcon className={styles.protein} />
          Protein
        </li>
        <li className="chip">
          <CarbsIcon className={styles.carbs} />
          Carbs
        </li>
        <li className="chip">
          <FatIcon className={styles.fat} />
          Fat
        </li>
      </ul>
    </div>
  );
}
