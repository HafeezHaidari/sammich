"use client";

import {
  type ReactNode,
  type Ref,
  type RefObject,
  useEffect,
  useId,
  useImperativeHandle,
  useLayoutEffect,
  useRef,
} from "react";
import { flushSync } from "react-dom";
import styles from "./Dialog.module.css";

export interface DialogHandle {
  /** Closes it. The browser returns the focus to the button that opened it. */
  close: () => void;
}

interface Props {
  ref: Ref<DialogHandle>;
  title: string;
  /** Gets the focus if the button that opened the dialog is gone, for example after a refresh. */
  fallback: RefObject<HTMLElement | null>;
  /**
   * While this is true, Escape and the back button of Android do not close it. Usually because a request is running and
   * its result has to be shown.
   */
  running?: RefObject<boolean>;
  /** Called after it was closed, also with Escape or the back button of Android. Remove the dialog then. */
  onClose: () => void;
  children: ReactNode;
}

/**
 * A modal dialog. It is open as long as it is rendered. Render it next to the data and not inside of it, so that a
 * refresh cannot remove it.
 */
export function Dialog({ ref, title, fallback, running, onClose, children }: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  const closed = useRef(false);
  const titleId = useId();

  // Before the effects of the content, because nothing in a closed dialog can get the focus.
  useLayoutEffect(() => {
    if (dialog.current && !dialog.current.open) {
      dialog.current.showModal();
    }
  }, []);

  function close() {
    if (closed.current) {
      return;
    }
    closed.current = true;
    dialog.current?.close();
    // At once. The event of the browser comes later, and until then the button could not open it again.
    flushSync(onClose);
    if (document.activeElement === document.body) {
      fallback.current?.focus();
    }
  }

  useImperativeHandle(ref, () => ({ close }));

  return (
    <dialog
      ref={dialog}
      className={styles.dialog}
      aria-labelledby={titleId}
      onCancel={(event) => {
        event.preventDefault();
        if (!running?.current) {
          close();
        }
      }}
      onClose={() => {
        // Browsers let a page prevent this only once in a row.
        if (running?.current && !closed.current) {
          dialog.current?.showModal();
        } else {
          close();
        }
      }}
    >
      <h2 id={titleId}>
        <bdi>{title}</bdi>
      </h2>
      {children}
    </dialog>
  );
}

interface QuestionProps {
  text: string;
  confirm: string;
  cancel: string;
  /** The text of the button to confirm while the request is running. */
  progress?: string;
  busy?: boolean;
  /** Why it failed, inside of role="alert". */
  errors?: ReactNode;
  onConfirm: () => void;
  onCancel: () => void;
}

/** Asks before something that cannot be undone. The text gets the focus, so a repeated Enter confirms nothing. */
export function Question(props: QuestionProps) {
  const { text, confirm, cancel, progress = "Deleting …", busy = false, errors, onConfirm, onCancel } = props;
  const question = useRef<HTMLParagraphElement>(null);

  useEffect(() => question.current?.focus(), []);

  return (
    <>
      <p ref={question} tabIndex={-1} className={styles.question}>
        {text}
      </p>
      <div>
        {errors}
        <div className={styles.buttons}>
          <button type="button" className="danger" aria-disabled={busy} onClick={onConfirm}>
            {busy ? progress : confirm}
          </button>
          <button type="button" aria-disabled={busy} onClick={() => !busy && onCancel()}>
            {cancel}
          </button>
        </div>
      </div>
    </>
  );
}
