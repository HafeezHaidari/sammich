import type { Day, Entry } from "@/lib/api";
import { formatNumber, formatTime } from "@/lib/format";
import styles from "./Entries.module.css";

export function Entries({ day }: { day: Day }) {
  return (
    <section className={styles.section} aria-labelledby="entries">
      <h2 id="entries">Entries</h2>
      {day.entries.length === 0 ? (
        <p className="muted">Nothing is logged for today yet.</p>
      ) : (
        <ul className={styles.list}>
          {day.entries.map((entry) => (
            <Item key={entry.id} entry={entry} timezone={day.timezone} />
          ))}
        </ul>
      )}
    </section>
  );
}

function Item({ entry, timezone }: { entry: Entry; timezone: string }) {
  return (
    <li className={styles.item}>
      <div className={styles.row}>
        <time className="muted" dateTime={entry.eatenAt}>
          {formatTime(entry.eatenAt, timezone)}
        </time>
        <span className={styles.kcal}>{formatNumber(entry.kcal)} kcal</span>
      </div>
      <p className={styles.title}>
        {/* Names can be in any language and direction. */}
        <bdi className={styles.name}>{entry.name}</bdi>
        {entry.amount !== null && (
          <span>
            {formatNumber(entry.amount)} {entry.basis === "ML" ? "ml" : "g"}
          </span>
        )}
        {entry.estimated && <span className={styles.estimate}>Estimate</span>}
      </p>
      <p className={styles.macros}>
        <span>Protein {formatNumber(entry.protein)} g</span>
        <span>Carbs {formatNumber(entry.carbs)} g</span>
        <span>Fat {formatNumber(entry.fat)} g</span>
      </p>
    </li>
  );
}
