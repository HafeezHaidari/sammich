"use client";

import { type RefObject, useRef, useState } from "react";
import { ApiError, deleteTargets, loadTargets, saveTargets, type Targets } from "@/lib/api";
import { formatDate, formatNumber } from "@/lib/format";
import { hasNoValue, type TargetsChange } from "@/lib/targetsForm";
import { useLoad } from "@/lib/useLoad";
import { useSubmit } from "@/lib/useSubmit";
import { Dialog, type DialogHandle, Question } from "./Dialog";
import { FormErrors } from "./Field";
import { Screen } from "./Screen";
import { TargetsForm } from "./TargetsForm";
import styles from "./TargetsPage.module.css";
import type { PageProps } from "./Today";

export function TargetsPage({ focusHeading, onUnauthorized }: PageProps) {
  const { data, error, loading, isUpToDate, refresh, refreshIfOld, change } = useLoad(loadTargets, onUnauthorized);
  const [notice, setNotice] = useState<string | null>(null);
  // Next to the list and not inside of it, so that no refresh can close the dialog.
  const [deleting, setDeleting] = useState<string | null>(null);
  const [wasSaved, setWasSaved] = useState(false);
  const isDeleted = useRef(false);
  const heading = useRef<HTMLHeadingElement>(null);
  const upcomingHeading = useRef<HTMLHeadingElement>(null);

  function refreshNow() {
    setNotice(null);
    setWasSaved(false);
    refresh();
  }

  async function save(targets: TargetsChange) {
    setNotice(null);
    setWasSaved(false);
    try {
      const saved = await change(() => saveTargets(targets));
      setWasSaved(true);
      return saved;
    } catch (failure) {
      // Nobody may know whether they were stored.
      refreshIfOld();
      throw failure;
    }
  }

  async function remove(effectiveFrom: string) {
    setWasSaved(false);
    try {
      await change(() => deleteTargets(effectiveFrom));
      setNotice(`The targets from ${formatDate(effectiveFrom)} were deleted.`);
      setWasSaved(true);
    } catch (failure) {
      if (!(failure instanceof ApiError && failure.kind === "notFound")) {
        throw failure;
      }
      setNotice(`The targets from ${formatDate(effectiveFrom)} were already deleted, or they have started.`);
      refresh();
    }
    isDeleted.current = true;
  }

  const current = data?.current ?? null;

  return (
    <>
      <Screen
        title="Targets"
        heading={heading}
        focusHeading={focusHeading}
        actions={
          // A normal link, because each page has its own Content Security Policy.
          // eslint-disable-next-line @next/next/no-html-link-for-pages
          <a className="button" href="/">
            Today
          </a>
        }
        loading={loading}
        hasData={data !== null}
        error={error}
        oldDataText={wasSaved ? "Your change was saved, but you see old data." : "You see old data."}
        notice={notice}
        onRetry={refreshNow}
      >
        {data && (
          <div className={styles.columns}>
            <div className={styles.column}>
              <section className={styles.card} aria-labelledby="current">
                <h2 id="current">Current targets</h2>
                {current === null || hasNoValue(current) ? (
                  <p>No targets are set for today. Enter them in the form, or ask Claude to suggest some.</p>
                ) : (
                  <>
                    <Values targets={current} />
                    <p className="muted">
                      Since <time dateTime={current.effectiveFrom}>{formatDate(current.effectiveFrom)}</time>
                    </p>
                  </>
                )}
              </section>
              <section className={styles.card} aria-labelledby="upcoming">
                <h2 id="upcoming" ref={upcomingHeading} tabIndex={-1}>
                  Upcoming targets
                </h2>
                {data.upcoming.length === 0 ? (
                  <p className="muted">None are planned.</p>
                ) : (
                  <ul className={styles.list}>
                    {data.upcoming.map((targets) => (
                      <Upcoming
                        key={targets.effectiveFrom}
                        targets={targets}
                        onDelete={() => {
                          setNotice(null);
                          setDeleting(targets.effectiveFrom);
                        }}
                      />
                    ))}
                  </ul>
                )}
              </section>
            </div>
            <TargetsForm
              targets={data}
              isUpToDate={isUpToDate}
              onSave={save}
            />
          </div>
        )}
      </Screen>
      {deleting !== null && (
        <DeleteDialog
          fallback={upcomingHeading}
          effectiveFrom={deleting}
          onDelete={() => remove(deleting)}
          onClose={() => {
            setDeleting(null);
            // Nobody may know whether they were deleted.
            const mayBeDeleted = refreshIfOld();
            // The button that opened the dialog has the focus, but may disappear with the next answer.
            if (isDeleted.current || mayBeDeleted) {
              isDeleted.current = false;
              upcomingHeading.current?.focus();
            }
          }}
        />
      )}
    </>
  );
}

function Upcoming({ targets, onDelete }: { targets: Targets; onDelete: () => void }) {
  const id = `from-${targets.effectiveFrom}`;
  return (
    <li className={styles.item}>
      <div className={styles.content}>
        <h3 id={id}>
          From <time dateTime={targets.effectiveFrom}>{formatDate(targets.effectiveFrom)}</time>
        </h3>
        {hasNoValue(targets) ? <p>No targets</p> : <Values targets={targets} />}
      </div>
      <button
        type="button"
        id={`${id}-delete`}
        aria-labelledby={`${id}-delete ${id}`}
        onClick={(event) => {
          // Safari does not focus a clicked button, so the focus could not return to it.
          event.currentTarget.focus();
          onDelete();
        }}
      >
        Delete
      </button>
    </li>
  );
}

function Values({ targets }: { targets: Targets }) {
  const text = (value: number | null, unit: string) => (value === null ? "No target" : `${formatNumber(value)} ${unit}`);
  return (
    <dl className={styles.values}>
      <div>
        <dt>Energy</dt>
        <dd>{text(targets.kcal, "kcal")}</dd>
      </div>
      <div>
        <dt>Protein</dt>
        <dd>{text(targets.protein, "g")}</dd>
      </div>
      <div>
        <dt>Carbs</dt>
        <dd>{text(targets.carbs, "g")}</dd>
      </div>
      <div>
        <dt>Fat</dt>
        <dd>{text(targets.fat, "g")}</dd>
      </div>
    </dl>
  );
}

const NO_LABELS = {};

interface DeleteProps {
  fallback: RefObject<HTMLElement | null>;
  effectiveFrom: string;
  onDelete: () => Promise<void>;
  onClose: () => void;
}

function DeleteDialog({ fallback, effectiveFrom, onDelete, onClose }: DeleteProps) {
  const dialog = useRef<DialogHandle>(null);
  const noForm = useRef(null);
  const { busy, other, error, run, running } = useSubmit(noForm, NO_LABELS);
  return (
    <Dialog
      ref={dialog}
      title={`Targets from ${formatDate(effectiveFrom)}`}
      fallback={fallback}
      running={running}
      onClose={onClose}
    >
      <Question
        text="Delete these upcoming targets? This cannot be undone."
        confirm="Yes, delete"
        cancel="Keep targets"
        busy={busy}
        errors={<FormErrors other={other} error={error} />}
        onConfirm={async () => {
          if (await run(onDelete)) {
            dialog.current?.close();
          }
        }}
        onCancel={() => dialog.current?.close()}
      />
    </Dialog>
  );
}
