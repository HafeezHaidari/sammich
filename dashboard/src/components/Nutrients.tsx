import type { Progress } from "@/lib/api";
import { formatNumber, formatPercent, formatWithoutSign } from "@/lib/format";
import styles from "./Nutrients.module.css";

/** The API sends all three or none of target, remaining and percent. */
interface WithTarget {
  consumed: number;
  target: number;
  remaining: number;
  percent: number;
}

function hasTarget(value: Progress): value is WithTarget {
  return value.target !== null && value.remaining !== null && value.percent !== null;
}

export function Energy({ kcal }: { kcal: Progress }) {
  if (!hasTarget(kcal)) {
    return (
      <section className={styles.energy} aria-label="Energy">
        <p className={styles.headline}>
          <span className={styles.large}>{formatNumber(kcal.consumed)}</span> kcal eaten
        </p>
      </section>
    );
  }
  const isOver = kcal.remaining < 0;
  return (
    <section className={styles.energy} aria-label="Energy">
      <p className={isOver ? `${styles.headline} ${styles.over}` : styles.headline}>
        {isOver && <OverIcon />}
        <span className={styles.large}>{formatWithoutSign(kcal.remaining)}</span> {isOver ? "kcal over" : "kcal left"}
      </p>
      <Bar name="Energy" value={kcal} />
      <p className="muted">
        {formatNumber(kcal.consumed)} of {formatNumber(kcal.target)} kcal eaten
      </p>
    </section>
  );
}

export function Macro({ name, value }: { name: string; value: Progress }) {
  if (!hasTarget(value)) {
    return (
      <div className={styles.macro}>
        <h2>{name}</h2>
        <p>{formatNumber(value.consumed)} g eaten</p>
      </div>
    );
  }
  const isOver = value.remaining < 0;
  return (
    <div className={styles.macro}>
      <h2>{name}</h2>
      <p className={isOver ? styles.over : styles.remaining}>
        {isOver && <OverIcon />}
        {formatWithoutSign(value.remaining)} g {isOver ? "over" : "left"}
      </p>
      <Bar name={name} value={value} />
      <p className={`muted ${styles.detail}`}>
        {formatNumber(value.consumed)} of {formatNumber(value.target)} g eaten
      </p>
    </div>
  );
}

/** The element itself stops at 100. */
function Bar({ name, value }: { name: string; value: WithTarget }) {
  return (
    <progress
      className={value.remaining < 0 ? `${styles.bar} ${styles.barOver}` : styles.bar}
      max={100}
      value={value.percent}
      aria-label={name}
      aria-valuetext={formatPercent(value.percent)}
    />
  );
}

function OverIcon() {
  return (
    <svg className={styles.icon} viewBox="0 0 16 16" aria-hidden="true">
      <path d="M8 1 15.5 14.5H.5Z" fill="currentColor" />
      <path d="M8 6v4M8 11.7v1.3" stroke="var(--surface)" strokeWidth="1.6" />
    </svg>
  );
}
