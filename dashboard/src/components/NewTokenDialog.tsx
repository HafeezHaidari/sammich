"use client";

import { type RefObject, useEffect, useRef, useState } from "react";
import type { CreatedToken } from "@/lib/api";
import { quote } from "@/lib/format";
import { Dialog, type DialogHandle } from "./Dialog";
import formStyles from "./Form.module.css";
import styles from "./TokensPage.module.css";

interface Props {
  fallback: RefObject<HTMLElement | null>;
  created: CreatedToken;
  /** Must forget the token. */
  onClose: () => void;
}

/** Shows a new token until the user closes it with the button or leaves the page. */
export function NewTokenDialog({ fallback, created, onClose }: Props) {
  const [copy, setCopy] = useState<"copied" | "refused" | null>(null);
  const dialog = useRef<DialogHandle>(null);
  const text = useRef<HTMLParagraphElement>(null);
  const value = useRef<HTMLElement>(null);
  // The token cannot be shown again, so Escape must not remove it by accident.
  const staysOpen = useRef(true);

  // Not the button to copy, because a repeated Enter would replace what is on the clipboard.
  useEffect(() => text.current?.focus(), []);

  // Browsers keep a page as it was, to show it again after going back.
  useEffect(() => {
    const onLeave = () => dialog.current?.close();
    window.addEventListener("pagehide", onLeave);
    return () => window.removeEventListener("pagehide", onLeave);
  }, []);

  async function copyToken() {
    try {
      // Without HTTPS, browsers have no clipboard at all.
      await navigator.clipboard.writeText(created.token);
      setCopy("copied");
    } catch {
      if (value.current) {
        getSelection()?.selectAllChildren(value.current);
      }
      setCopy("refused");
    }
  }

  return (
    <Dialog ref={dialog} title="Your new token" fallback={fallback} running={staysOpen} onClose={onClose}>
      <p ref={text} tabIndex={-1} className={styles.text}>
        Copy the token for {quote(created.accessToken.label)} now. It is shown only once. Whoever has it can use it, so
        keep it secret.
      </p>
      {/* Not an input, because browsers store their text. No translation, because it would send the token away. */}
      <code ref={value} className={styles.token} translate="no">
        {created.token}
      </code>
      <div>
        <div role="status" className={formStyles.region}>
          {copy === "copied" && <p>The token was copied.</p>}
          {copy === "refused" && (
            <p className={styles.warning}>
              <strong>This browser did not allow copying.</strong> The token is selected, so that you can copy it
              yourself.
            </p>
          )}
        </div>
        <div className={formStyles.buttons}>
          <button type="button" className="primary" onClick={copyToken}>
            Copy token
          </button>
          <button type="button" onClick={() => dialog.current?.close()}>
            Close
          </button>
        </div>
      </div>
    </Dialog>
  );
}
