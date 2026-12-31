import type { Day, Progress } from "@/lib/api";
import { formatNumber, formatPercent, formatWithoutSign } from "@/lib/format";
import { WarningIcon } from "./Icons";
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

/** The card for the calories and the macronutrients of a day. */
export function DailyStack({ day }: { day: Pick<Day, "kcal" | "protein" | "carbs" | "fat"> }) {
  const { kcal, protein, carbs, fat } = day;
  return (
    <section className={`card ${styles.stack}`} aria-labelledby="stack">
      <header className={styles.header}>
        <div>
          <h2 id="stack">Daily stack</h2>
          {hasTarget(kcal) && (
            <p className="muted">
              {formatNumber(kcal.consumed)} of {formatNumber(kcal.target)} kcal eaten
            </p>
          )}
        </div>
        {hasTarget(kcal) && (
          <p className="chip">
            {formatPercent(kcal.percent)}
            <span className={styles.used}>&nbsp;used</span>
          </p>
        )}
      </header>
      <div className={styles.values}>
        <Energy kcal={kcal} />
        <section className={styles.macros} aria-label="Macronutrients">
          <Macro name="Protein" value={protein} />
          <Macro name="Carbs" value={carbs} />
          <Macro name="Fat" value={fat} />
        </section>
      </div>
    </section>
  );
}

function Energy({ kcal }: { kcal: Progress }) {
  if (!hasTarget(kcal)) {
    return (
      <p className={styles.eaten}>
        <span className={styles.number}>{formatNumber(kcal.consumed)}</span> <span>kcal eaten</span>
      </p>
    );
  }
  const isOver = kcal.remaining < 0;
  const remaining = formatWithoutSign(kcal.remaining);
  return (
    <div className={isOver ? `${styles.energy} ${styles.over}` : styles.energy}>
      <Ring percent={kcal.percent} />
      <p className={styles.center}>
        <span className={remaining.length > 5 ? `${styles.number} ${styles.long}` : styles.number}>{remaining}</span>{" "}
        <span className={styles.unit}>
          {isOver && <WarningIcon className={styles.warning} />}
          {isOver ? "kcal over" : "kcal left"}
        </span>
      </p>
    </div>
  );
}

/** With a length of 100, the percentage of the API is the length of the line. Above 100, the ring is full. */
function Ring({ percent }: { percent: number }) {
  const filled = Math.min(percent, 100);
  const circle = { cx: 55, cy: 55, r: 50, fill: "none", stroke: "currentColor", strokeWidth: 10 };
  return (
    <svg
      className={styles.ring}
      viewBox="0 0 110 110"
      role="progressbar"
      aria-label="Energy"
      aria-valuemin={0}
      aria-valuemax={100}
      aria-valuenow={filled}
      aria-valuetext={formatPercent(percent)}
    >
      <circle {...circle} className={styles.ringTrack} />
      {/* A line without a length would still show its round ends as a dot. */}
      {filled > 0 && (
        <circle
          {...circle}
          pathLength="100"
          strokeDasharray={`${filled} 100`}
          strokeLinecap="round"
          transform="rotate(-90 55 55)"
        />
      )}
    </svg>
  );
}

const FILLS = { Energy: styles.energyBar, Protein: styles.protein, Carbs: styles.carbs, Fat: styles.fat };

interface MacroProps {
  name: keyof typeof FILLS;
  value: Progress;
  unit?: "g" | "kcal";
}

/** A line with a bar, for a macronutrient or for the energy of a day in a list. */
export function Macro({ name, value, unit = "g" }: MacroProps) {
  if (!hasTarget(value)) {
    return (
      <div className={styles.macro}>
        <h3>{name}</h3>
        <p className={styles.detail}>{formatNumber(value.consumed)} {unit} eaten</p>
      </div>
    );
  }
  const isOver = value.remaining < 0;
  return (
    <div className={isOver ? `${styles.macro} ${styles.over}` : styles.macro}>
      <h3>{name}</h3>
      <p className={styles.remaining}>
        {isOver && <WarningIcon className={styles.warning} />}
        {formatWithoutSign(value.remaining)} {unit} {isOver ? "over" : "left"}
      </p>
      {/* The element itself stops at 100. */}
      <progress
        className={`${styles.bar} ${FILLS[name]}`}
        max={100}
        value={value.percent}
        aria-label={name}
        aria-valuetext={formatPercent(value.percent)}
      />
      <p className={styles.detail}>
        {formatNumber(value.consumed)} of {formatNumber(value.target)} {unit} eaten
      </p>
    </div>
  );
}
