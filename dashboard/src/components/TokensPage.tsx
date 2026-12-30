"use client";

import { type RefObject, useCallback, useRef, useState } from "react";
import { flushSync } from "react-dom";
import {
  type AccessToken,
  ApiError,
  type ClientKind,
  createToken,
  type CreatedToken,
  loadTokens,
  revokeToken,
} from "@/lib/api";
import { formatInstant, quote } from "@/lib/format";
import { isUnclear, useLoad } from "@/lib/useLoad";
import { useSubmit } from "@/lib/useSubmit";
import { Dialog, type DialogHandle, Question } from "./Dialog";
import { FormErrors } from "./Field";
import { NewTokenDialog } from "./NewTokenDialog";
import { Screen } from "./Screen";
import type { PageProps } from "./Today";
import { KIND_NAMES, TokenForm } from "./TokenForm";
import styles from "./TokensPage.module.css";

export function TokensPage({ focusHeading, onUnauthorized }: PageProps) {
  /** The only place that ever holds the value of a token. */
  const [created, setCreated] = useState<CreatedToken | null>(null);
  /** What was sent when no clear answer came. Nobody knows whether this token exists. */
  const [unseen, setUnseen] = useState<{ kind: ClientKind; label: string } | null>(null);
  const [revoking, setRevoking] = useState<AccessToken | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [wasSaved, setWasSaved] = useState(false);
  const isShown = useRef(false);
  const sessionHasEnded = useRef(false);
  const isRevoked = useRef(false);
  const heading = useRef<HTMLHeadingElement>(null);
  const listHeading = useRef<HTMLHeadingElement>(null);
  const warning = useRef<HTMLParagraphElement>(null);
  const createButton = useRef<HTMLButtonElement>(null);

  // The login would remove a token that nobody can ever see again. So it waits until the dialog is closed.
  const onSessionEnded = useCallback(
    (dataWasShown: boolean) => {
      if (isShown.current) {
        sessionHasEnded.current = true;
      } else {
        onUnauthorized(dataWasShown);
      }
    },
    [onUnauthorized],
  );
  const { data: tokens, error, loading, refresh, refreshIfOld, change } = useLoad(loadTokens, onSessionEnded);

  function refreshNow() {
    setNotice(null);
    setWasSaved(false);
    refresh();
  }

  /**
   * Returns whether a token was created. Fails only if surely none was. Both results are on the screen and have the focus before it returns, so
   * a repeated Enter cannot send the form again.
   */
  async function create(kind: ClientKind, label: string) {
    setNotice(null);
    setWasSaved(false);
    try {
      await change(async () => {
        const result = await createToken(kind, label);
        // Before the list is loaded again, because its answer can be a 401.
        isShown.current = true;
        flushSync(() => {
          setCreated(result);
          setUnseen(null);
          setWasSaved(true);
        });
      });
      return true;
    } catch (failure) {
      if (!isUnclear(failure)) {
        throw failure;
      }
      flushSync(() => setUnseen({ kind, label: label.trim() }));
      warning.current?.focus();
      refreshIfOld();
      return false;
    }
  }

  async function revoke({ id, kind, label }: AccessToken) {
    setWasSaved(false);
    try {
      await change(() => revokeToken(id));
      setNotice(`${quote(label)} was revoked.`);
      setWasSaved(true);
    } catch (failure) {
      if (!(failure instanceof ApiError && failure.kind === "notFound")) {
        throw failure;
      }
      setNotice(`${quote(label)} was already revoked, or it has ended.`);
      refresh();
    }
    isRevoked.current = true;
    if (unseen?.kind === kind && unseen.label === label) {
      setUnseen(null);
    }
  }

  return (
    <>
      <Screen
        page="tokens"
        heading={heading}
        focusHeading={focusHeading}
        loading={loading}
        hasData={tokens !== null}
        error={error}
        oldDataText={wasSaved ? "Your change was saved, but you see an old list." : "You see an old list."}
        notice={notice}
        onRetry={refreshNow}
      >
        {tokens && (
          <div className={styles.columns}>
            <TokenForm button={createButton} onCreate={create}>
              {unseen && (
                <p ref={warning} tabIndex={-1} className={styles.warning}>
                  <strong>No clear answer came from the server.</strong> A token with the label {quote(unseen.label)} may
                  have been created that nobody has seen. If it is in the list, revoke it before you create another one.
                </p>
              )}
            </TokenForm>
            <section className={`card ${styles.card}`} aria-labelledby="tokens">
              <h2 id="tokens" ref={listHeading} tabIndex={-1}>
                Tokens and logins
              </h2>
              <p className="muted">All of these have access now. Times are those of this device.</p>
              <ul className={styles.list}>
                {tokens.map((token) => (
                  <Item
                    key={token.id}
                    token={token}
                    onRevoke={() => {
                      setNotice(null);
                      setRevoking(token);
                    }}
                  />
                ))}
              </ul>
            </section>
          </div>
        )}
      </Screen>
      {/* Both are next to the list and not inside of it, so that no refresh can close them. */}
      {created && (
        <NewTokenDialog
          fallback={createButton}
          created={created}
          onClose={() => {
            isShown.current = false;
            setCreated(null);
            if (sessionHasEnded.current) {
              onUnauthorized(true);
            }
          }}
        />
      )}
      {revoking && (
        <RevokeDialog
          fallback={listHeading}
          token={revoking}
          onRevoke={() => revoke(revoking)}
          onClose={() => {
            setRevoking(null);
            // Nobody may know whether it was revoked.
            const mayBeRevoked = refreshIfOld();
            // The button that opened the dialog has the focus, but may disappear with the next answer.
            if (isRevoked.current || mayBeRevoked) {
              isRevoked.current = false;
              listHeading.current?.focus();
            }
          }}
        />
      )}
    </>
  );
}

function Item({ token, onRevoke }: { token: AccessToken; onRevoke: () => void }) {
  const id = `token-${token.id}`;
  return (
    <li className={styles.item}>
      <div className={styles.content}>
        <h3 id={id}>
          <bdi>{token.label}</bdi>
        </h3>
        <p>{KIND_NAMES[token.kind]}</p>
        {/* Several can have the same label, so the time is part of the button's name. */}
        <p id={`${id}-created`} className={styles.time}>
          Created <Time instant={token.createdAt} />
        </p>
        <p className={styles.time}>
          {token.lastUsedAt === null ? (
            "Never used"
          ) : (
            <>
              Last used <Time instant={token.lastUsedAt} />
            </>
          )}
        </p>
        {token.expiresAt !== null && (
          <p className={styles.time}>
            Ends <Time instant={token.expiresAt} />
          </p>
        )}
      </div>
      <button
        type="button"
        id={`${id}-revoke`}
        aria-labelledby={`${id}-revoke ${id} ${id}-created`}
        onClick={(event) => {
          // Safari does not focus a clicked button, so the focus could not return to it.
          event.currentTarget.focus();
          onRevoke();
        }}
      >
        Revoke
      </button>
    </li>
  );
}

function Time({ instant }: { instant: string }) {
  return <time dateTime={instant}>{formatInstant(instant)}</time>;
}

const NO_LABELS = {};

interface RevokeProps {
  fallback: RefObject<HTMLElement | null>;
  token: AccessToken;
  onRevoke: () => Promise<void>;
  onClose: () => void;
}

function RevokeDialog({ fallback, token, onRevoke, onClose }: RevokeProps) {
  const dialog = useRef<DialogHandle>(null);
  const noForm = useRef(null);
  const { busy, other, error, run, running } = useSubmit(noForm, NO_LABELS);
  const created = formatInstant(token.createdAt);
  return (
    <Dialog ref={dialog} title={token.label} fallback={fallback} running={running} onClose={onClose}>
      <Question
        text={
          token.kind === "SESSION"
            ? `Revoke this login, created ${created}? Its browser has to log in again. It may be the one you are using now.`
            : `Revoke this token, created ${created}? ${quote(token.label)} stops working at once. This cannot be undone.`
        }
        confirm="Yes, revoke"
        cancel="Keep access"
        progress="Revoking …"
        busy={busy}
        errors={<FormErrors other={other} error={error} />}
        onConfirm={async () => {
          if (await run(onRevoke)) {
            dialog.current?.close();
          }
        }}
        onCancel={() => dialog.current?.close()}
      />
    </Dialog>
  );
}
